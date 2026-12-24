package com.huanchengfly.tieba.post.ui.page.main.notifications

import android.os.SystemClock
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Scaffold
import androidx.compose.material.Tab
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.theme.compose.subtleDivider
import com.huanchengfly.tieba.post.ui.page.LocalNavigator
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.destinations.SearchPageDestination
import com.huanchengfly.tieba.post.ui.page.main.notifications.list.NotificationsListPage
import com.huanchengfly.tieba.post.ui.page.main.notifications.list.NotificationsType
import com.huanchengfly.tieba.post.ui.widgets.compose.ActionItem
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoadHorizontalPager
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PagerTabIndicator
import com.huanchengfly.tieba.post.ui.widgets.compose.TabRow
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.VerticalDivider
import com.huanchengfly.tieba.post.ui.widgets.compose.accountNavIconIfCompact
import com.ramcosta.composedestinations.annotation.DeepLink
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

private val SegmentRedDot = Color(0xFFFF3B30)
private const val DOUBLE_TAP_WINDOW_MS = 380L

@Composable
private fun NotificationTabTitle(
    title: String,
    selected: Boolean,
    showBadge: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showBadge) {
            Spacer(modifier = Modifier.width(3.dp))
            Box(
                modifier = Modifier
                    .offset(y = (-4).dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(SegmentRedDot)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Destination(
    deepLinks = [
        DeepLink(uriPattern = "tblite://notifications/{initialTab}")
    ]
)
@Composable
fun NotificationsPage(
    navigator: DestinationsNavigator,
    initialTab: Int = 0,
) {
    ProvideNavigator(navigator = navigator) {
        NotificationsContent(
            initialTab = initialTab,
            asStandalone = true,
            onBack = { navigator.navigateUp() },
        )
    }
}

@Composable
fun NotificationsPage(
    initialTab: Int = 0,
) {
    NotificationsContent(
        initialTab = initialTab,
        asStandalone = false,
        onBack = null,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationsContent(
    initialTab: Int,
    asStandalone: Boolean,
    onBack: (() -> Unit)?,
) {
    val navigator = LocalNavigator.current
    val haptic = LocalHapticFeedback.current
    val unreadSummary by TiebaMessageUnreadStore.summary.collectAsState()
    val locateFlows = remember {
        List(3) { MutableSharedFlow<Unit>(extraBufferCapacity = 4) }
    }

    LaunchedEffect(Unit) {
        TiebaMessageUnreadStore.refreshFromServer()
    }

    val pages = listOf<Pair<String, (@Composable () -> Unit)>>(
        stringResource(id = R.string.title_reply_me) to @Composable {
            NotificationsListPage(
                type = NotificationsType.ReplyMe,
                locateUnreadFlow = locateFlows[0],
            )
        },
        stringResource(id = R.string.title_at_me) to @Composable {
            NotificationsListPage(
                type = NotificationsType.AtMe,
                locateUnreadFlow = locateFlows[1],
            )
        },
        stringResource(id = R.string.title_agree_me) to @Composable {
            NotificationsListPage(
                type = NotificationsType.AgreeMe,
                locateUnreadFlow = locateFlows[2],
            )
        },
    )

    val safeInitial = initialTab.coerceIn(0, pages.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial) { pages.size }
    val coroutineScope = rememberCoroutineScope()
    var lastTapIndex by remember { mutableIntStateOf(-1) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    val handleTabClick: (Int) -> Unit = { index ->
        val now = SystemClock.uptimeMillis()
        val isDoubleTap = index == lastTapIndex && (now - lastTapMs) < DOUBLE_TAP_WINDOW_MS
        if (isDoubleTap) {
            lastTapIndex = -1
            lastTapMs = 0L
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            coroutineScope.launch {
                if (pagerState.currentPage != index) {
                    pagerState.animateScrollToPage(index)
                }
                locateFlows[index].tryEmit(Unit)
            }
        } else {
            lastTapIndex = index
            lastTapMs = now
            if (pagerState.currentPage != index) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(index)
                }
            }
        }
    }

    val tabBar: @Composable () -> Unit = {
        TabRow(
            selectedTabIndex = pagerState.currentPage,
            indicator = { tabPositions ->
                PagerTabIndicator(
                    pagerState = pagerState,
                    tabPositions = tabPositions,
                )
            },
            divider = {},
            backgroundColor = Color.Transparent,
            contentColor = ExtendedTheme.colors.onTopBarActive,
        ) {
            pages.forEachIndexed { index, pair ->
                val isSelected = pagerState.currentPage == index
                Tab(
                    text = {
                        NotificationTabTitle(
                            title = pair.first,
                            selected = isSelected,
                            showBadge = unreadSummary.hasUnread(index),
                        )
                    },
                    selected = isSelected,
                    selectedContentColor = ExtendedTheme.colors.onTopBarActive,
                    unselectedContentColor = ExtendedTheme.colors.onTopBarSecondary,
                    onClick = { handleTabClick(index) },
                )
            }
        }
        VerticalDivider(
            color = ExtendedTheme.colors.subtleDivider,
            thickness = 0.5.dp
        )
    }

    if (asStandalone) {
        MyScaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                TitleCentredToolbar(
                    title = { Text(text = stringResource(id = R.string.title_notifications)) },
                    navigationIcon = {
                        BackNavigationIcon { onBack?.invoke() }
                    },
                    content = { tabBar() },
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { paddingValues ->
            LazyLoadHorizontalPager(
                state = pagerState,
                contentPadding = paddingValues,
                key = { pages[it].first },
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
                userScrollEnabled = true,
            ) {
                pages[it].second()
            }
        }
    } else {
        Scaffold(
            backgroundColor = Color.Transparent,
            topBar = {
                Toolbar(
                    title = stringResource(id = R.string.title_notifications),
                    navigationIcon = accountNavIconIfCompact(),
                    actions = {
                        ActionItem(
                            icon = Icons.Rounded.Search,
                            contentDescription = stringResource(id = R.string.title_search)
                        ) {
                            navigator.navigate(SearchPageDestination)
                        }
                    },
                    content = { tabBar() },
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) { paddingValues ->
            LazyLoadHorizontalPager(
                state = pagerState,
                contentPadding = paddingValues,
                key = { pages[it].first },
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.Top,
                userScrollEnabled = true,
            ) {
                pages[it].second()
            }
        }
    }
}
