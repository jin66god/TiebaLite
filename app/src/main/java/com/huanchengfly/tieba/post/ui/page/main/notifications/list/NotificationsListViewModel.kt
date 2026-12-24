package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.util.fastMap
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.huanchengfly.tieba.post.api.TiebaApi
import com.huanchengfly.tieba.post.api.models.MessageListBean
import com.huanchengfly.tieba.post.api.retrofit.RetrofitTiebaApi
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.arch.BaseViewModel
import com.huanchengfly.tieba.post.arch.CommonUiEvent
import com.huanchengfly.tieba.post.arch.PartialChange
import com.huanchengfly.tieba.post.arch.PartialChangeProducer
import com.huanchengfly.tieba.post.arch.UiEvent
import com.huanchengfly.tieba.post.arch.UiIntent
import com.huanchengfly.tieba.post.arch.UiState
import com.huanchengfly.tieba.post.ui.page.main.notifications.TiebaMessageUnreadStore
import com.huanchengfly.tieba.post.utils.BlockManager.shouldBlock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

abstract class NotificationsListViewModel :
    BaseViewModel<NotificationsListUiIntent, NotificationsListPartialChange, NotificationsListUiState, NotificationsListUiEvent>() {

    override fun createInitialState(): NotificationsListUiState = NotificationsListUiState()

    override fun dispatchEvent(partialChange: NotificationsListPartialChange): UiEvent? =
        when (partialChange) {
            is NotificationsListPartialChange.Refresh.Failure -> CommonUiEvent.Toast(partialChange.error.getErrorMessage())
            is NotificationsListPartialChange.LoadMore.Failure -> CommonUiEvent.Toast(partialChange.error.getErrorMessage())
            else -> null
        }
}

@Stable
@HiltViewModel
class ReplyMeListViewModel @Inject constructor() : NotificationsListViewModel() {
    override fun createPartialChangeProducer():
            PartialChangeProducer<NotificationsListUiIntent, NotificationsListPartialChange, NotificationsListUiState> {
        return NotificationsListPartialChangeProducer(NotificationsType.ReplyMe)
    }
}

@Stable
@HiltViewModel
class AtMeListViewModel @Inject constructor() : NotificationsListViewModel() {
    override fun createPartialChangeProducer():
            PartialChangeProducer<NotificationsListUiIntent, NotificationsListPartialChange, NotificationsListUiState> {
        return NotificationsListPartialChangeProducer(NotificationsType.AtMe)
    }
}

@Stable
@HiltViewModel
class AgreeMeListViewModel @Inject constructor() : NotificationsListViewModel() {
    override fun createPartialChangeProducer():
            PartialChangeProducer<NotificationsListUiIntent, NotificationsListPartialChange, NotificationsListUiState> {
        return NotificationsListPartialChangeProducer(NotificationsType.AgreeMe)
    }
}

private class NotificationsListPartialChangeProducer(private val type: NotificationsType) :
    PartialChangeProducer<NotificationsListUiIntent, NotificationsListPartialChange, NotificationsListUiState> {

    private val tabIndex: Int
        get() = when (type) {
            NotificationsType.ReplyMe -> 0
            NotificationsType.AtMe -> 1
            NotificationsType.AgreeMe -> 2
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun toPartialChangeFlow(intentFlow: Flow<NotificationsListUiIntent>): Flow<NotificationsListPartialChange> =
        merge(
            intentFlow.filterIsInstance<NotificationsListUiIntent.Refresh>().flatMapConcat { produceRefreshPartialChange() },
            intentFlow.filterIsInstance<NotificationsListUiIntent.LoadMore>().flatMapConcat { it.produceLoadMorePartialChange() },
            intentFlow.filterIsInstance<NotificationsListUiIntent.MarkItemRead>().flatMapConcat {
                TiebaMessageUnreadStore.markItemRead(it.itemId)
                flowOf(NotificationsListPartialChange.MarkItemRead(it.itemId, tabIndex))
            },
            intentFlow.filterIsInstance<NotificationsListUiIntent.MarkAllRead>().flatMapConcat {
                flowOf(NotificationsListPartialChange.MarkAllRead)
            },
        )

    private fun produceRefreshPartialChange(): Flow<NotificationsListPartialChange.Refresh> {
        if (type == NotificationsType.AgreeMe) {
            return RetrofitTiebaApi.NEW_TIEBA_API.agreeMeRawFlow(lastId = "0", rn = 20)
                .map<JsonObject, NotificationsListPartialChange.Refresh> { json ->
                    val (items, hasMore, nextCursor) = parseAgreeMeResponse(json)
                    val decorated = decorateUnread(items, tabIndex, applyHint = true)
                    TiebaMessageUnreadStore.updateLoadedUnreadCount(tabIndex, decorated.count { it.isUnread })
                    NotificationsListPartialChange.Refresh.Success(
                        data = decorated,
                        hasMore = hasMore,
                        nextCursor = nextCursor,
                    )
                }
                .onStart { emit(NotificationsListPartialChange.Refresh.Start) }
                .catch { emit(NotificationsListPartialChange.Refresh.Failure(it)) }
        }

        return (when (type) {
            NotificationsType.ReplyMe -> TiebaApi.getInstance().replyMeFlow()
            NotificationsType.AtMe -> TiebaApi.getInstance().atMeFlow()
            NotificationsType.AgreeMe -> error("unreachable")
        }).map<MessageListBean, NotificationsListPartialChange.Refresh> { messageListBean ->
            val raw = (if (type == NotificationsType.ReplyMe) messageListBean.replyList else messageListBean.atList)
                ?: emptyList()
            val mapped = raw.fastMap { it.toItemData() }
            val decorated = decorateUnread(mapped, tabIndex, applyHint = true)
            TiebaMessageUnreadStore.updateLoadedUnreadCount(tabIndex, decorated.count { it.isUnread })
            NotificationsListPartialChange.Refresh.Success(
                data = decorated,
                hasMore = messageListBean.page?.hasMore == "1",
                nextCursor = "",
            )
        }
            .onStart { emit(NotificationsListPartialChange.Refresh.Start) }
            .catch { emit(NotificationsListPartialChange.Refresh.Failure(it)) }
    }

    private fun NotificationsListUiIntent.LoadMore.produceLoadMorePartialChange(): Flow<NotificationsListPartialChange.LoadMore> {
        if (type == NotificationsType.AgreeMe) {
            return RetrofitTiebaApi.NEW_TIEBA_API.agreeMeRawFlow(lastId = lastCursor.ifEmpty { "0" }, rn = 20)
                .map<JsonObject, NotificationsListPartialChange.LoadMore> { json ->
                    val (items, hasMore, nextCursor) = parseAgreeMeResponse(json)
                    val decorated = decorateUnread(items, tabIndex, applyHint = false)
                    NotificationsListPartialChange.LoadMore.Success(
                        currentPage = page,
                        data = decorated,
                        hasMore = hasMore && items.isNotEmpty(),
                        nextCursor = nextCursor,
                    )
                }
                .onStart { emit(NotificationsListPartialChange.LoadMore.Start) }
                .catch { emit(NotificationsListPartialChange.LoadMore.Failure(currentPage = page, error = it)) }
        }

        return (when (type) {
            NotificationsType.ReplyMe -> TiebaApi.getInstance().replyMeFlow(page = page)
            NotificationsType.AtMe -> TiebaApi.getInstance().atMeFlow(page = page)
            NotificationsType.AgreeMe -> error("unreachable")
        }).map<MessageListBean, NotificationsListPartialChange.LoadMore> { messageListBean ->
            val raw = (if (type == NotificationsType.ReplyMe) messageListBean.replyList else messageListBean.atList)
                ?: emptyList()
            val decorated = decorateUnread(raw.fastMap { it.toItemData() }, tabIndex, applyHint = false)
            NotificationsListPartialChange.LoadMore.Success(
                currentPage = page,
                data = decorated,
                hasMore = messageListBean.page?.hasMore == "1",
                nextCursor = "",
            )
        }
            .onStart { emit(NotificationsListPartialChange.LoadMore.Start) }
            .catch { emit(NotificationsListPartialChange.LoadMore.Failure(currentPage = page, error = it)) }
    }
}

private fun MessageListBean.MessageInfoBean.toItemData(): MessageItemData {
    val stableId = "${threadId.orEmpty()}_${postId.orEmpty()}_${replyer?.id.orEmpty()}_${time.orEmpty()}"
    val tsSec = time?.toLongOrNull() ?: 0L
    val tsMs = if (tsSec > 100_000_000_000L) tsSec else tsSec * 1000L
    val serverUnread = unread == "1" || unread.equals("true", ignoreCase = true)
    return MessageItemData(
        info = this,
        blocked = shouldBlock(),
        itemId = stableId,
        createTimeMs = tsMs,
        isUnread = serverUnread,
    )
}

private fun decorateUnread(
    items: List<MessageItemData>,
    tabIndex: Int,
    applyHint: Boolean,
): List<MessageItemData> {
    val result = items.map { item ->
        val localRead = TiebaMessageUnreadStore.isLocallyRead(item.itemId, item.createTimeMs)
        if (localRead) item.copy(isUnread = false) else item
    }.toMutableList()

    if (applyHint) {
        val hint = TiebaMessageUnreadStore.pendingHint(tabIndex)
        if (hint > 0) {
            var currentUnread = result.count { it.isUnread }
            if (currentUnread < hint) {
                for (i in result.indices) {
                    if (result[i].isUnread) continue
                    if (TiebaMessageUnreadStore.isLocallyRead(result[i].itemId, result[i].createTimeMs)) continue
                    result[i] = result[i].copy(isUnread = true)
                    currentUnread++
                    if (currentUnread >= hint) break
                }
            }
        }
    }
    return result
}

/**
 * 解析贴吧 `/c/u/feed/agreeme` 原始响应（核对自官方客户端与 aiotieba）：
 * - `agree_list` 中点赞人位于 `agreeer`，帖子信息位于 `thread_info`，被赞内容位于 `post_info`
 * - `type`: 1=回复 / 2=楼中楼 / 3=主题帖；`id` 为下一页游标
 */
private fun parseAgreeMeResponse(root: JsonObject): Triple<List<MessageItemData>, Boolean, String> {
    val dataObj = root.getAsJsonObject("data") ?: root
    val array = dataObj.getAsJsonArray("agree_list") ?: root.getAsJsonArray("agree_list")
    val items = mutableListOf<MessageItemData>()
    var lastId = ""

    if (array != null) {
        for (elem in array) {
            val raw = elem.asJsonObject ?: continue
            val agreeer = raw.getAsJsonObject("agreeer")
                ?: raw.getAsJsonObject("user_info")
                ?: raw.getAsJsonObject("user")
            val threadInfo = raw.getAsJsonObject("thread_info")
            val postInfo = raw.getAsJsonObject("post_info")

            val agreeId = jsonText(raw.get("id") ?: raw.get("agree_id"))
            if (agreeId.isNotEmpty()) lastId = agreeId

            val threadId = firstNonEmpty(
                jsonText(threadInfo?.get("id") ?: threadInfo?.get("tid") ?: threadInfo?.get("thread_id")),
                jsonText(raw.get("thread_id") ?: raw.get("tid")),
            )
            val postId = firstNonEmpty(
                jsonText(postInfo?.get("id") ?: postInfo?.get("pid") ?: postInfo?.get("post_id")),
                jsonText(raw.get("post_id") ?: raw.get("pid")),
            )
            val userId = firstNonEmpty(
                jsonText(agreeer?.get("id") ?: agreeer?.get("uid") ?: agreeer?.get("user_id")),
                jsonText(raw.get("user_id") ?: raw.get("uid")),
            )
            val userName = firstNonEmpty(
                jsonText(agreeer?.get("name_show") ?: agreeer?.get("nick_name_new") ?: agreeer?.get("nick_name") ?: agreeer?.get("name")),
                jsonText(raw.get("name_show") ?: raw.get("user_name")),
                "贴吧用户",
            )
            val portrait = firstNonEmpty(
                jsonText(agreeer?.get("portrait")),
                jsonText(raw.get("user_portrait") ?: raw.get("portrait")),
            ).substringBefore("?")

            val title = firstNonEmpty(
                jsonText(threadInfo?.get("title")),
                jsonText(raw.get("thread_title") ?: raw.get("title")),
            )
            val postSnippet = firstNonEmpty(
                extractRichText(postInfo?.get("content")),
                extractRichText(raw.get("content")),
                extractRichText(threadInfo?.get("content")),
            )
            val agreeType = jsonText(raw.get("type")).toIntOrNull() ?: 0
            val actionLabel = when (agreeType) {
                1 -> "赞了你的回复"
                2 -> "赞了你的评论"
                3 -> "赞了你的帖子"
                else -> if (postId.isEmpty()) "赞了你的帖子" else "赞了你的回复"
            }
            val displayContent = if (postSnippet.isNotEmpty()) "$actionLabel：$postSnippet" else actionLabel

            val rawTime = firstNonEmpty(
                jsonText(raw.get("time")),
                jsonText(raw.get("agree_time")),
                jsonText(raw.get("create_time")),
            )
            val tsNum = rawTime.toLongOrNull() ?: 0L
            val tsSec = if (tsNum > 100_000_000_000L) tsNum / 1000L else tsNum
            val tsMs = if (tsNum > 100_000_000_000L) tsNum else tsNum * 1000L

            val info = MessageListBean.MessageInfoBean(
                isFloor = if (agreeType == 2) "1" else "0",
                title = title.ifEmpty { null },
                content = displayContent,
                quoteContent = null,
                replyer = MessageListBean.ReplyerInfoBean(
                    id = userId.ifEmpty { "0" },
                    name = userName,
                    nameShow = userName,
                    portrait = portrait,
                ),
                threadId = threadId.ifEmpty { null },
                postId = postId.ifEmpty { "0" },
                time = tsSec.toString(),
                unread = "0",
            )
            val stableId = "agree_${agreeId.ifEmpty { "${threadId}_${postId}_${userId}_$tsSec" }}"
            items.add(
                MessageItemData(
                    info = info,
                    blocked = info.shouldBlock(),
                    itemId = stableId,
                    createTimeMs = tsMs,
                    isUnread = false,
                )
            )
        }
    }

    val pageObj = dataObj.getAsJsonObject("page") ?: root.getAsJsonObject("page")
    val hasMoreStr = firstNonEmpty(
        jsonText(pageObj?.get("has_more")),
        jsonText(dataObj.get("has_more")),
        jsonText(root.get("has_more")),
    )
    val hasMore = hasMoreStr == "1" || hasMoreStr.equals("true", ignoreCase = true)
    return Triple(items, hasMore, lastId)
}

private fun extractRichText(elem: JsonElement?): String {
    if (elem == null || elem.isJsonNull) return ""
    if (elem.isJsonPrimitive) return elem.asString.trim()
    if (!elem.isJsonArray) return ""
    val sb = StringBuilder()
    for (item in elem.asJsonArray) {
        if (!item.isJsonObject) continue
        val obj = item.asJsonObject
        when (jsonText(obj.get("type")).toIntOrNull() ?: 0) {
            2 -> {
                val emo = firstNonEmpty(jsonText(obj.get("c")), jsonText(obj.get("text")))
                if (emo.isNotEmpty()) sb.append(if (emo.startsWith("#(")) emo else "#($emo)")
            }
            3, 20 -> sb.append("[图片]")
            5 -> sb.append("[视频]")
            9 -> sb.append("[语音]")
            1 -> sb.append(firstNonEmpty(jsonText(obj.get("text")), jsonText(obj.get("link"))))
            else -> sb.append(firstNonEmpty(jsonText(obj.get("text")), jsonText(obj.get("c"))))
        }
    }
    return sb.toString().trim()
}

private fun jsonText(elem: JsonElement?): String {
    if (elem == null || elem.isJsonNull) return ""
    return runCatching {
        if (elem.isJsonPrimitive) elem.asString.trim() else ""
    }.getOrDefault("")
}

private fun firstNonEmpty(vararg values: String): String {
    for (v in values) {
        val t = v.trim()
        if (t.isNotEmpty() && t != "null") return t
    }
    return ""
}

enum class NotificationsType {
    ReplyMe, AtMe, AgreeMe
}

sealed interface NotificationsListUiIntent : UiIntent {
    data object Refresh : NotificationsListUiIntent

    data class LoadMore(val page: Int, val lastCursor: String = "") : NotificationsListUiIntent

    data class MarkItemRead(val itemId: String) : NotificationsListUiIntent

    data object MarkAllRead : NotificationsListUiIntent
}

sealed interface NotificationsListPartialChange : PartialChange<NotificationsListUiState> {
    data class MarkItemRead(val itemId: String, val tabIndex: Int) : NotificationsListPartialChange {
        override fun reduce(oldState: NotificationsListUiState): NotificationsListUiState {
            var changed = false
            val updated = oldState.data.map { item ->
                if (item.itemId == itemId && item.isUnread) {
                    changed = true
                    item.copy(isUnread = false)
                } else {
                    item
                }
            }.toImmutableList()
            if (changed) {
                TiebaMessageUnreadStore.updateLoadedUnreadCount(tabIndex, updated.count { it.isUnread })
            }
            return if (changed) oldState.copy(data = updated) else oldState
        }
    }

    data object MarkAllRead : NotificationsListPartialChange {
        override fun reduce(oldState: NotificationsListUiState): NotificationsListUiState {
            if (oldState.data.none { it.isUnread }) return oldState
            return oldState.copy(
                data = oldState.data.map { if (it.isUnread) it.copy(isUnread = false) else it }.toImmutableList()
            )
        }
    }

    sealed class Refresh private constructor() : NotificationsListPartialChange {
        override fun reduce(oldState: NotificationsListUiState): NotificationsListUiState =
            when (this) {
                Start -> oldState.copy(isRefreshing = true)
                is Success -> oldState.copy(
                    isRefreshing = false,
                    currentPage = 1,
                    data = data.toImmutableList(),
                    hasMore = hasMore,
                    lastCursor = nextCursor,
                )

                is Failure -> oldState.copy(isRefreshing = false)
            }

        data object Start : Refresh()

        data class Success(
            val data: List<MessageItemData>,
            val hasMore: Boolean,
            val nextCursor: String = "",
        ) : Refresh()

        data class Failure(
            val error: Throwable,
        ) : Refresh()
    }

    sealed class LoadMore private constructor() : NotificationsListPartialChange {
        override fun reduce(oldState: NotificationsListUiState): NotificationsListUiState =
            when (this) {
                Start -> oldState.copy(isLoadingMore = true)
                is Success -> {
                    val existingIds = oldState.data.mapTo(HashSet()) { it.itemId }
                    val uniqueData = data.filter { item ->
                        item.itemId !in existingIds && oldState.data.none { it.info == item.info }
                    }
                    oldState.copy(
                        isLoadingMore = false,
                        currentPage = currentPage,
                        data = (oldState.data + uniqueData).toImmutableList(),
                        hasMore = hasMore,
                        lastCursor = nextCursor.ifEmpty { oldState.lastCursor },
                    )
                }

                is Failure -> oldState.copy(isLoadingMore = false)
            }

        data object Start : LoadMore()

        data class Success(
            val currentPage: Int,
            val data: List<MessageItemData>,
            val hasMore: Boolean,
            val nextCursor: String = "",
        ) : LoadMore()

        data class Failure(
            val currentPage: Int,
            val error: Throwable,
        ) : LoadMore()
    }
}

@Immutable
data class MessageItemData(
    val info: MessageListBean.MessageInfoBean,
    val blocked: Boolean = info.shouldBlock(),
    val itemId: String = "${info.threadId.orEmpty()}_${info.postId.orEmpty()}_${info.replyer?.id.orEmpty()}_${info.time.orEmpty()}",
    val createTimeMs: Long = 0L,
    val isUnread: Boolean = false,
)

data class NotificationsListUiState(
    val isRefreshing: Boolean = true,
    val isLoadingMore: Boolean = false,
    val currentPage: Int = 1,
    val hasMore: Boolean = true,
    val lastCursor: String = "",
    val data: ImmutableList<MessageItemData> = persistentListOf(),
) : UiState

sealed interface NotificationsListUiEvent : UiEvent
