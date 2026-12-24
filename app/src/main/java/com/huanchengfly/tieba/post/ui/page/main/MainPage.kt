package com.huanchengfly.tieba.post.ui.page.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import android.os.SystemClock
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.huanchengfly.tieba.post.LocalDevicePosture
import com.huanchengfly.tieba.post.LocalNotificationCountFlow
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.arch.BaseComposeActivity.Companion.LocalWindowSizeClass
import com.huanchengfly.tieba.post.arch.GlobalEvent
import com.huanchengfly.tieba.post.arch.collectPartialAsState
import com.huanchengfly.tieba.post.arch.emitGlobalEvent
import com.huanchengfly.tieba.post.arch.pageViewModel
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.rememberPreferenceAsState
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowHeightSizeClass
import com.huanchengfly.tieba.post.ui.common.windowsizeclass.WindowWidthSizeClass
import com.huanchengfly.tieba.post.ui.page.ProvideNavigator
import com.huanchengfly.tieba.post.ui.page.main.explore.ExplorePage
import com.huanchengfly.tieba.post.ui.page.main.home.HomePage
import com.huanchengfly.tieba.post.ui.page.main.home.HomeUiIntent
import com.huanchengfly.tieba.post.ui.page.main.home.HomeViewModel
import com.huanchengfly.tieba.post.ui.page.main.notifications.TiebaMessageUnreadStore
import com.huanchengfly.tieba.post.ui.page.main.notifications.NotificationsPage
import com.huanchengfly.tieba.post.ui.page.main.user.UserPage
import com.huanchengfly.tieba.post.ui.utils.DevicePosture
import com.huanchengfly.tieba.post.ui.utils.MainNavigationContentPosition
import com.huanchengfly.tieba.post.ui.utils.MainNavigationType
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoadHorizontalPager
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.FloatingDock
import com.huanchengfly.tieba.post.ui.widgets.compose.DockAutoHideTranslate
import com.huanchengfly.tieba.post.ui.widgets.compose.DockBottomMargin
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootNavGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import com.huanchengfly.tieba.post.utils.AccountUtil.LocalAccount

@Composable
private fun NavigationWrapper(
    currentPosition: Int,
    onChangePosition: (position: Int) -> Unit,
    onReselected: (position: Int) -> Unit,
    navigationItems: ImmutableList<NavigationItem>,
    navigationType: MainNavigationType,
    navigationContentPosition: MainNavigationContentPosition,
    content: @Composable () -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = navigationType == MainNavigationType.PERMANENT_NAVIGATION_DRAWER) {
            NavigationDrawerContent(
                currentPosition = currentPosition,
                onChangePosition = onChangePosition,
                onReselected = onReselected,
                navigationItems = navigationItems,
                navigationContentPosition = navigationContentPosition
            )
        }
        AnimatedVisibility(visible = navigationType == MainNavigationType.NAVIGATION_RAIL) {
            NavigationRail(
                currentPosition = currentPosition,
                onChangePosition = onChangePosition,
                onReselected = onReselected,
                navigationItems = navigationItems,
                navigationContentPosition = navigationContentPosition
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalAnimationGraphicsApi::class)
@RootNavGraph(start = true)
@Destination
@Composable
fun MainPage(
    navigator: DestinationsNavigator,
    viewModel: MainViewModel = pageViewModel<MainUiIntent, MainViewModel>(emptyList()),
) {
    val windowSizeClass = LocalWindowSizeClass.current
    val account = LocalAccount.current
    val windowHeightSizeClass by rememberUpdatedState(newValue = windowSizeClass.heightSizeClass)
    val windowWidthSizeClass by rememberUpdatedState(newValue = windowSizeClass.widthSizeClass)
    val foldingDevicePosture by LocalDevicePosture.current

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val unreadSummary by TiebaMessageUnreadStore.summary.collectAsState()

    val notificationCountFlow = LocalNotificationCountFlow.current
    LaunchedEffect(null) {
        notificationCountFlow.collect {
            viewModel.send(MainUiIntent.NewMessage.Receive(it))
            TiebaMessageUnreadStore.refreshFromServer()
        }
    }

    LaunchedEffect(account?.uid) {
        if (account != null) {
            TiebaMessageUnreadStore.refreshFromServer()
        } else {
            TiebaMessageUnreadStore.resetForLogout()
        }
    }

    val hideExplore by rememberPreferenceAsState(
        key = booleanPreferencesKey("hideExplore"),
        defaultValue = LocalContext.current.appPreferences.hideExplore
    )
    val defaultStart by rememberPreferenceAsState(
        key = intPreferencesKey("defaultStart"),
        defaultValue = LocalContext.current.appPreferences.defaultStart
    )
    val pageCount by remember {
        derivedStateOf {
            if (hideExplore) 3 else 4
        }
    }
    val pagerState = rememberPagerState(
        pageCount = { pageCount },
        initialPage = if (hideExplore && defaultStart > 0) defaultStart - 1 else defaultStart
    )

    LaunchedEffect(hideExplore) {
        if (pagerState.currentPage == 3 && hideExplore) {
            pagerState.scrollToPage(2)
        }
    }

    val floatingBottomNav by rememberPreferenceAsState(
        key = booleanPreferencesKey("floatingBottomNav"),
        defaultValue = LocalContext.current.appPreferences.floatingBottomNav
    )
    val autoHideBottomBar by rememberPreferenceAsState(
        key = booleanPreferencesKey("auto_hide_bottom_bar"),
        defaultValue = LocalContext.current.appPreferences.autoHideBottomBar
    )

    val homeViewModel = if (account != null) {
        pageViewModel<HomeUiIntent, HomeViewModel>(listOf(HomeUiIntent.Refresh))
    } else pageViewModel()

    val coroutineScope = rememberCoroutineScope()
    val themeColors = ExtendedTheme.colors
    val navigationItems by remember {
        derivedStateOf {
            listOfNotNull(
                NavigationItem(
                    id = "home",
                    icon = { AnimatedImageVector.animatedVectorResource(id = R.drawable.ic_animated_rounded_inventory_2) },
                    title = { stringResource(id = R.string.title_main) },
                    content = {
                        HomePage(
                            viewModel = homeViewModel,
                            canOpenExplore = !LocalContext.current.appPreferences.hideExplore
                        ) {
                            coroutineScope.launch {
                                pagerState.scrollToPage(1)
                            }
                        }
                    }
                ),
                if (hideExplore) null
                else NavigationItem(
                    id = "explore",
                    icon = {
                        AnimatedImageVector.animatedVectorResource(id = R.drawable.ic_animated_toy_fans)
                    },
                    title = { stringResource(id = R.string.title_explore) },
                    content = {
                        ExplorePage()
                    }
                ),
                NavigationItem(
                    id = "notification",
                    icon = {
                        AnimatedImageVector.animatedVectorResource(id = R.drawable.ic_animated_rounded_notifications)
                    },
                    title = { stringResource(id = R.string.title_notifications) },
                    badge = unreadSummary.total > 0,
                    badgeText = if (unreadSummary.total > 99) "99+" else unreadSummary.total.toString(),
                    content = {
                        NotificationsPage()
                    }
                ),
                NavigationItem(
                    id = "user",
                    icon = {
                        AnimatedImageVector.animatedVectorResource(id = R.drawable.ic_animated_rounded_person)
                    },
                    title = { stringResource(id = R.string.title_user) },
                    content = {
                        UserPage()
                    }
                ),
            ).toImmutableList()
        }
    }
    val navigationType by remember {
        derivedStateOf {
            when (windowWidthSizeClass) {
                WindowWidthSizeClass.Compact -> {
                    MainNavigationType.BOTTOM_NAVIGATION
                }

                WindowWidthSizeClass.Medium -> {
                    MainNavigationType.NAVIGATION_RAIL
                }

                WindowWidthSizeClass.Expanded -> {
                    if (foldingDevicePosture is DevicePosture.BookPosture) {
                        MainNavigationType.NAVIGATION_RAIL
                    } else {
                        MainNavigationType.PERMANENT_NAVIGATION_DRAWER
                    }
                }

                else -> {
                    MainNavigationType.BOTTOM_NAVIGATION
                }
            }
        }
    }

    /**
     * Content inside Navigation Rail/Drawer can also be positioned at top, bottom or center for
     * ergonomics and reachability depending upon the height of the device.
     */
    val navigationContentPosition by remember {
        derivedStateOf {
            when (windowHeightSizeClass) {
                WindowHeightSizeClass.Compact -> {
                    MainNavigationContentPosition.TOP
                }

                WindowHeightSizeClass.Medium,
                WindowHeightSizeClass.Expanded -> {
                    MainNavigationContentPosition.CENTER
                }

                else -> {
                    MainNavigationContentPosition.TOP
                }
            }
        }
    }
    var lastNotificationTapAt by remember { mutableLongStateOf(0L) }
    var pendingNotificationReselectJob by remember { mutableStateOf<Job?>(null) }

    val onChangePosition: (Int) -> Unit = { targetIndex ->
        val itemId = navigationItems.getOrNull(targetIndex)?.id
        if (itemId == "notification") {
            lastNotificationTapAt = SystemClock.elapsedRealtime()
            pendingNotificationReselectJob?.cancel()
            pendingNotificationReselectJob = null
        } else {
            lastNotificationTapAt = 0L
            pendingNotificationReselectJob?.cancel()
            pendingNotificationReselectJob = null
        }
        coroutineScope.launch { pagerState.scrollToPage(targetIndex) }
    }

    val onReselected: (Int) -> Unit = { targetIndex ->
        val itemId = navigationItems.getOrNull(targetIndex)?.id
        if (itemId == "notification") {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNotificationTapAt in 1..380L) {
                lastNotificationTapAt = 0L
                pendingNotificationReselectJob?.cancel()
                pendingNotificationReselectJob = null
                TiebaMessageUnreadStore.markAllRead()
                viewModel.send(MainUiIntent.NewMessage.Clear)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                context.toastShort(context.getString(R.string.toast_all_messages_marked_read))
            } else {
                lastNotificationTapAt = now
                pendingNotificationReselectJob?.cancel()
                pendingNotificationReselectJob = coroutineScope.launch {
                    delay(380L)
                    emitGlobalEvent(GlobalEvent.Refresh(key = "notification"))
                }
            }
        } else if (itemId != null) {
            coroutineScope.emitGlobalEvent(GlobalEvent.Refresh(key = itemId))
        }
    }
    val floatingLayout = navigationType == MainNavigationType.BOTTOM_NAVIGATION && floatingBottomNav
    val dockAutoHide = floatingLayout && autoHideBottomBar
    val navigationBarsInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 液态玻璃底栏的采样源：内容层经 layerBackdrop 录制，Dock 从中折射采样
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(themeColors.background)
        drawContent()
    }
    var dockHiddenByScroll by remember { mutableStateOf(false) }
    val dockAutoHideConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -3f) dockHiddenByScroll = true
                else if (available.y > 3f) dockHiddenByScroll = false
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (available.y < -100f) dockHiddenByScroll = true
                else if (available.y > 100f) dockHiddenByScroll = false
                return Velocity.Zero
            }
        }
    }
    // 切换底部标签时唤出底栏，避免新列表带着隐藏状态出现
    LaunchedEffect(pagerState.currentPage) {
        dockHiddenByScroll = false
    }
    val density = LocalDensity.current
    val dockHideTranslatePx = with(density) { (DockAutoHideTranslate + navigationBarsInset).toPx() }
    val dockHideProgress by animateFloatAsState(
        targetValue = if (dockHiddenByScroll) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = EaseOutCubic),
        label = "dockHideProgress"
    )
    val safeCurrentPosition = pagerState.currentPage.coerceIn(0, navigationItems.lastIndex.coerceAtLeast(0))
    ProvideNavigator(navigator = navigator) {
        NavigationWrapper(
            currentPosition = safeCurrentPosition,
            onChangePosition = onChangePosition,
            onReselected = onReselected,
            navigationItems = navigationItems,
            navigationType = navigationType,
            navigationContentPosition = navigationContentPosition
        ) {
            CompositionLocalProvider(
                LocalMainBottomInsets provides if (floatingLayout) MainBottomBreathing + navigationBarsInset else 0.dp
            ) {
                MyScaffold(
                    backgroundColor = Color.Transparent,
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        AnimatedVisibility(visible = navigationType == MainNavigationType.BOTTOM_NAVIGATION && !floatingBottomNav) {
                            BottomNavigation(
                                currentPosition = safeCurrentPosition,
                                onChangePosition = onChangePosition,
                                onReselected = onReselected,
                                navigationItems = navigationItems,
                                themeColors = themeColors,
                            )
                        }
                    }
                ) { paddingValues ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (dockAutoHide) Modifier.nestedScroll(dockAutoHideConnection) else Modifier
                            )
                    ) {
                        LazyLoadHorizontalPager(
                            contentPadding = paddingValues,
                            state = pagerState,
                            key = { navigationItems[it].id },
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (floatingLayout) Modifier.layerBackdrop(glassBackdrop) else Modifier),
                            verticalAlignment = Alignment.Top,
                            userScrollEnabled = false
                        ) {
                            navigationItems[it].content()
                        }
                        if (floatingLayout) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = DockBottomMargin + navigationBarsInset)
                                    .offset {
                                        IntOffset(0, (dockHideTranslatePx * dockHideProgress).roundToInt())
                                    }
                            ) {
                                FloatingDock(
                                    currentPosition = safeCurrentPosition,
                                    onChangePosition = onChangePosition,
                                    onReselected = onReselected,
                                    navigationItems = navigationItems,
                                    backdrop = glassBackdrop,
                                    themeColors = themeColors
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    BackHandler(enabled = pagerState.currentPage != 0) {
        coroutineScope.launch {
            pagerState.scrollToPage(0)
        }
    }
}

