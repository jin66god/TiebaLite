package com.huanchengfly.tieba.post.ui.page.main.notifications

import android.content.Context
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.utils.AccountUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

data class TiebaUnreadSummary(
    val reply: Int = 0,
    val at: Int = 0,
    val agree: Int = 0,
    val dm: Int = 0,
) {
    val total: Int get() = reply + at + agree + dm
    fun hasUnread(tabIndex: Int): Boolean = when (tabIndex) {
        0 -> reply > 0
        1 -> at > 0
        2 -> agree > 0
        else -> false
    }
}

/**
 * 消息分栏（回复我的 / 提到我的 / 赞我的）未读状态中心：
 * - 统一管理分栏红点、底栏总角标、本地逐项已读与「双击底栏消息一键已读」
 * - 按 uid 隔离持久化已读时间戳与已读消息 ID，防止刷新时旧红点复活
 */
object TiebaMessageUnreadStore {
    private const val PREF_NAME = "tieba_plus_msg_read_state"
    private const val MAX_STORED_IDS = 200

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { App.INSTANCE.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE) }
    private val readLock = Any()
    private val markAllGeneration = AtomicInteger(0)

    private val _summary = MutableStateFlow(TiebaUnreadSummary())
    val summary: StateFlow<TiebaUnreadSummary> = _summary.asStateFlow()

    private val _markAllReadSignal = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val markAllReadSignal: SharedFlow<Int> = _markAllReadSignal.asSharedFlow()

    // 记录哪些分类已在本地列表加载完成（未加载前以服务端 /c/s/msg 计数为准；加载后结合行内未读与新增提示）
    @Volatile private var replyLoaded = false
    @Volatile private var atLoaded = false
    @Volatile private var agreeLoaded = false

    @Volatile private var replyHint = 0
    @Volatile private var atHint = 0
    @Volatile private var agreeHint = 0

    private fun uid(): String = AccountUtil.getUid().orEmpty()
    private fun watermarkKey(uid: String) = "read_all_ms_$uid"
    private fun readIdsKey(uid: String) = "read_ids_$uid"

    fun isLocallyRead(itemId: String, createTimeMs: Long): Boolean {
        val currentUid = uid()
        if (currentUid.isEmpty()) return false
        synchronized(readLock) {
            val watermark = prefs.getLong(watermarkKey(currentUid), 0L)
            if (watermark > 0L && createTimeMs > 0L && createTimeMs <= watermark) return true
            if (itemId.isNotEmpty()) {
                val ids = prefs.getString(readIdsKey(currentUid), "").orEmpty()
                if (ids.isNotEmpty() && ids.split(',').contains(itemId)) return true
            }
            return false
        }
    }

    fun markItemRead(itemId: String) {
        val currentUid = uid()
        if (currentUid.isEmpty() || itemId.isEmpty()) return
        synchronized(readLock) {
            val list = prefs.getString(readIdsKey(currentUid), "").orEmpty()
                .split(',')
                .filter { it.isNotEmpty() }
                .toMutableList()
            list.remove(itemId)
            list.add(itemId)
            while (list.size > MAX_STORED_IDS) list.removeAt(0)
            prefs.edit().putString(readIdsKey(currentUid), list.joinToString(",")).apply()
        }
    }

    fun pendingHint(tabIndex: Int): Int = when (tabIndex) {
        0 -> replyHint
        1 -> atHint
        2 -> agreeHint
        else -> 0
    }

    fun updateLoadedUnreadCount(tabIndex: Int, unreadCount: Int) {
        val clamped = maxOf(unreadCount, 0)
        when (tabIndex) {
            0 -> {
                replyLoaded = true
                replyHint = clamped
            }
            1 -> {
                atLoaded = true
                atHint = clamped
            }
            2 -> {
                agreeLoaded = true
                agreeHint = clamped
            }
        }
        publishSummary()
    }

    fun applyServerCounts(reply: Int, at: Int, agree: Int) {
        val r = maxOf(reply, 0)
        val a = maxOf(at, 0)
        val g = maxOf(agree, 0)
        replyHint = if (replyLoaded) maxOf(replyHint, r) else r
        atHint = if (atLoaded) maxOf(atHint, a) else a
        agreeHint = if (agreeLoaded) maxOf(agreeHint, g) else g
        publishSummary()
    }

    fun refreshFromServer() {
        if (!AccountUtil.isLoggedIn()) {
            resetForLogout()
            return
        }
        val gen = markAllGeneration.get()
        scope.launch {
            runCatching {
                val msgBean = TiebaApi.getInstance().msgFlow().firstOrNull()?.message ?: return@runCatching
                if (gen != markAllGeneration.get()) return@runCatching
                val r = msgBean.replyMe?.toIntOrNull() ?: 0
                val a = msgBean.atMe?.toIntOrNull() ?: 0
                val g = msgBean.agreeMe?.toIntOrNull() ?: 0
                applyServerCounts(r, a, g)
            }
        }
    }

    /**
     * 双击底栏「消息」一键已读：
     * 立即清空分栏红点、列表行红点，并后台同步清零贴吧服务端计数。
     */
    fun markAllRead() {
        val gen = markAllGeneration.incrementAndGet()
        val currentUid = uid()
        if (currentUid.isNotEmpty()) {
            synchronized(readLock) {
                prefs.edit().putLong(watermarkKey(currentUid), System.currentTimeMillis()).apply()
            }
        }
        replyHint = 0
        atHint = 0
        agreeHint = 0
        publishSummary()
        _markAllReadSignal.tryEmit(gen)

        // 后台拉取三类首页以触发贴吧服务端清零未读计数
        if (AccountUtil.isLoggedIn()) {
            scope.launch {
                listOf(
                    async { runCatching { RetrofitTiebaApi.NEW_TIEBA_API.replyMeFlow(0).firstOrNull() } },
                    async { runCatching { RetrofitTiebaApi.NEW_TIEBA_API.atMeFlow(0).firstOrNull() } },
                    async { runCatching { RetrofitTiebaApi.NEW_TIEBA_API.agreeMeRawFlow("0", 1).firstOrNull() } },
                ).awaitAll()
            }
        }
    }

    fun resetForLogout() {
        replyLoaded = false
        atLoaded = false
        agreeLoaded = false
        replyHint = 0
        atHint = 0
        agreeHint = 0
        _summary.value = TiebaUnreadSummary()
    }

    private fun publishSummary() {
        _summary.value = TiebaUnreadSummary(
            reply = replyHint,
            at = atHint,
            agree = agreeHint,
            dm = 0,
        )
    }
}
