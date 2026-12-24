package com.huanchengfly.tieba.post.ui.page.main.notifications.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.cardBorderColor
import com.huanchengfly.tieba.post.ui.common.theme.compose.pullRefreshIndicator
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleCardSurface
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleDivider
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.SubPostsPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.ThreadPageDestination
import com.huanchengfly.tieba.post.ui.page.destinations.UserProfilePageDestination
import com.huanchengfly.tieba.post.ui.page.main.notifications.TiebaMessageUnreadStore
import com.huanchengfly.tieba.post.ui.widgets.compose.Avatar
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockTip
import com.huanchengfly.tieba.post.ui.widgets.compose.BlockableContent
import com.huanchengfly.tieba.post.ui.widgets.compose.Container
import com.huanchengfly.tieba.post.ui.widgets.compose.EmoticonText
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadMoreLayout
import com.huanchengfly.tieba.post.ui.widgets.compose.MyLazyColumn
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.UserHeader
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.debounceClickable
import com.huanchengfly.tieba.post.utils.DateTimeUtils
import com.huanchengfly.tieba.post.utils.StringUtil
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.SharedFlow

private val UnreadRedDot = Color(0xFFFF3B30)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun NotificationsListPage(
    type: NotificationsType,
    locateUnreadFlow: SharedFlow<Unit>? = null,
    viewModel: NotificationsListViewModel = when (type) {
        NotificationsType.ReplyMe -> pageViewModel<NotificationsListUiIntent, ReplyMeListViewModel>()
        NotificationsType.AtMe -> pageViewModel<NotificationsListUiIntent, AtMeListViewModel>()
        NotificationsType.AgreeMe -> pageViewModel<NotificationsListUiIntent, AgreeMeListViewModel>()
    }
) {
    LazyLoad(loaded = viewModel.initialized) {
        viewModel.send(NotificationsListUiIntent.Refresh)
        viewModel.initialized = true
    }
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val isRefreshing by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::isRefreshing,
        initial = false
    )
    val isLoadingMore by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::isLoadingMore,
        initial = false
    )
    val hasMore by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::hasMore,
        initial = true
    )
    val data by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::data,
        initial = persistentListOf()
    )
    val currentPage by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::currentPage,
        initial = 1
    )
    val lastCursor by viewModel.uiState.collectPartialAsState(
        prop1 = NotificationsListUiState::lastCursor,
        initial = ""
    )

    var lastUnreadCursor by remember { mutableIntStateOf(-1) }
    var pendingLocateAfterRefresh by remember { mutableStateOf(false) }
    val lazyListState = rememberLazyListState()

    // 响应双击底栏「消息」一键已读
    LaunchedEffect(Unit) {
        TiebaMessageUnreadStore.markAllReadSignal.collect {
            lastUnreadCursor = -1
            viewModel.send(NotificationsListUiIntent.MarkAllRead)
        }
    }

    // 响应双击顶部分段：定位到带有红点的未读消息
    LaunchedEffect(locateUnreadFlow) {
        locateUnreadFlow?.collect {
            if (isRefreshing && data.isEmpty()) {
                pendingLocateAfterRefresh = true
                return@collect
            }
            val unreadIndices = data.indices.filter { data[it].isUnread }
            if (unreadIndices.isEmpty()) {
                lastUnreadCursor = -1
                context.toastShort("当前分类无未读消息")
            } else {
                val target = unreadIndices.firstOrNull { it > lastUnreadCursor } ?: unreadIndices.first()
                lastUnreadCursor = target
                lazyListState.animateScrollToItem(target)
            }
        }
    }

    LaunchedEffect(isRefreshing, data) {
        if (pendingLocateAfterRefresh && !isRefreshing) {
            pendingLocateAfterRefresh = false
            val unreadIndices = data.indices.filter { data[it].isUnread }
            if (unreadIndices.isEmpty()) {
                lastUnreadCursor = -1
                context.toastShort("当前分类无未读消息")
            } else {
                val target = unreadIndices.first()
                lastUnreadCursor = target
                lazyListState.animateScrollToItem(target)
            }
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = { viewModel.send(NotificationsListUiIntent.Refresh) }
    )

    fun openMessageTarget(item: MessageItemData, useQuotePid: Boolean) {
        if (item.isUnread) {
            viewModel.send(NotificationsListUiIntent.MarkItemRead(item.itemId))
        }
        val info = item.info
        val tid = info.threadId?.toLongOrNull() ?: return
        val pid = info.postId?.toLongOrNull() ?: 0L
        if (info.isFloor == "1" && pid > 0L) {
            navigator.navigate(
                SubPostsPageDestination(
                    threadId = tid,
                    postId = if (useQuotePid) (info.quotePid?.toLongOrNull() ?: 0L) else 0L,
                    subPostId = pid,
                    loadFromSubPost = true
                )
            )
        } else {
            navigator.navigate(
                ThreadPageDestination(
                    threadId = tid,
                    postId = pid
                )
            )
        }
    }

    Box(
        modifier = Modifier.pullRefresh(pullRefreshState)
    ) {
        LoadMoreLayout(
            isLoading = isLoadingMore,
            onLoadMore = {
                viewModel.send(
                    NotificationsListUiIntent.LoadMore(
                        page = currentPage + 1,
                        lastCursor = lastCursor
                    )
                )
            },
            loadEnd = !hasMore,
            lazyListState = lazyListState,
        ) {
            MyLazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                state = lazyListState,
            ) {
                items(
                    items = data,
                    key = { it.itemId },
                ) { item ->
                    val info = item.info
                    Container {
                        Column {
                            BlockableContent(
                            blocked = item.blocked,
                            blockedTip = {
                                BlockTip {
                                    Text(
                                        text = stringResource(id = R.string.tip_blocked_message)
                                    )
                                }
                            },
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .debounceClickable(onClick = {
                                        openMessageTarget(item, useQuotePid = false)
                                    })
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (info.replyer != null) {
                                    UserHeader(
                                        avatar = {
                                            Box {
                                                Avatar(
                                                    data = StringUtil.getAvatarUrl(info.replyer.portrait),
                                                    size = Sizes.Small,
                                                    contentDescription = null
                                                )
                                                if (item.isUnread) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .align(Alignment.TopEnd)
                                                            .clip(CircleShape)
                                                            .background(UnreadRedDot)
                                                    )
                                                }
                                            }
                                        },
                                        name = {
                                            Text(
                                                text = info.replyer.nameShow ?: info.replyer.name ?: ""
                                            )
                                        },
                                        onClick = {
                                            if (item.isUnread) {
                                                viewModel.send(NotificationsListUiIntent.MarkItemRead(item.itemId))
                                            }
                                            info.replyer.id?.toLongOrNull()?.takeIf { it > 0L }?.let { uid ->
                                                navigator.navigate(UserProfilePageDestination(uid))
                                            }
                                        },
                                        desc = {
                                            val timeText = info.time?.takeIf { it.isNotEmpty() }?.let {
                                                DateTimeUtils.getRelativeTimeString(LocalContext.current, it)
                                            }.orEmpty()
                                            Text(text = timeText)
                                        },
                                    ) {}
                                }
                                EmoticonText(text = info.content ?: "")
                                val quoteText = when (type) {
                                    NotificationsType.ReplyMe -> {
                                        if ("1" == info.isFloor) {
                                            info.quoteContent
                                        } else {
                                            stringResource(
                                                id = R.string.text_message_list_item_reply_my_thread,
                                                info.title ?: ""
                                            )
                                        }
                                    }
                                    NotificationsType.AtMe -> info.title
                                    NotificationsType.AgreeMe -> info.title?.takeIf { it.isNotBlank() }?.let { "原贴：$it" }
                                }
                                if (quoteText != null) {
                                    EmoticonText(
                                        text = quoteText,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .debounceClickable(onClick = {
                                                openMessageTarget(item, useQuotePid = true)
                                            })
                                            .background(
                                                ExtendedTheme.colors.subtleCardSurface,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .border(
                                                width = 0.5.dp,
                                                color = ExtendedTheme.colors.cardBorderColor,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        color = ExtendedTheme.colors.textSecondary,
                                        fontSize = 12.5.sp,
                                    )
                                }
                            }
                        }
                            VerticalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = ExtendedTheme.colors.subtleDivider,
                                thickness = 0.5.dp
                            )
                        }
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = ExtendedTheme.colors.pullRefreshIndicator,
            contentColor = ExtendedTheme.colors.primary,
        )
    }
}
