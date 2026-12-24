package com.huanchengfly.tieba.post.ui.page.login

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.rememberScaffoldState
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.SnackbarDuration
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.api.retrofit.exception.getErrorMessage
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.page.webview.MyWebChromeClient
import com.huanchengfly.tieba.post.ui.page.webview.MyWebViewClient
import com.huanchengfly.tieba.post.ui.page.webview.isInternalHost
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.ClickMenu
import com.huanchengfly.tieba.post.ui.widgets.compose.LazyLoad
import com.huanchengfly.tieba.post.ui.widgets.compose.LoadingState
import com.huanchengfly.tieba.post.ui.widgets.compose.LocalSnackbarHostState
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.PromptDialog
import com.huanchengfly.tieba.post.ui.widgets.compose.Toolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.WebViewNavigator
import com.huanchengfly.tieba.post.ui.widgets.compose.WebView
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberMenuState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberSaveableWebViewState
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberWebViewNavigator
import com.huanchengfly.tieba.post.utils.AccountUtil
import com.huanchengfly.tieba.post.utils.AccountUtil.parseCookie
import com.huanchengfly.tieba.post.utils.ClientUtils
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

const val LOGIN_URL =
    "https://wappass.baidu.com/passport?login&u=https%3A%2F%2Ftieba.baidu.com%2Findex%2Ftbwise%2Fmine"

@SuppressLint("SetJavaScriptEnabled")
@Destination
@Composable
fun LoginPage(
    navigator: DestinationsNavigator,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val webViewState = rememberSaveableWebViewState()
    val webViewNavigator = rememberWebViewNavigator()
    var loaded by rememberSaveable {
        mutableStateOf(false)
    }
    var pageTitle by rememberSaveable {
        mutableStateOf("")
    }
    val displayPageTitle by remember {
        derivedStateOf {
            pageTitle.ifEmpty {
                context.getString(R.string.title_default)
            }
        }
    }
    val currentHost by remember {
        derivedStateOf {
            webViewState.lastLoadedUrl?.toUri()?.host.orEmpty().lowercase()
        }
    }
    val isExternalHost by remember {
        derivedStateOf {
            currentHost.isNotEmpty() && !isInternalHost(currentHost)
        }
    }

    DisposableEffect(Unit) {
        val job = coroutineScope.launch {
            snapshotFlow { webViewState.pageTitle }
                .filterNotNull()
                .filter { it.isNotEmpty() }
                .cancellable()
                .collect {
                    pageTitle = it
                }
        }
        onDispose {
            job.cancel()
        }
    }

    LazyLoad(loaded = loaded) {
        webViewNavigator.loadUrl(LOGIN_URL)
        loaded = true
    }

    val isLoading by remember {
        derivedStateOf {
            webViewState.loadingState is LoadingState.Loading
        }
    }

    val progress by remember {
        derivedStateOf {
            webViewState.loadingState.let {
                if (it is LoadingState.Loading) {
                    it.progress
                } else {
                    0f
                }
            }
        }
    }

    val animatedProgress by animateFloatAsState(targetValue = progress, label = "progress")

    // MyScaffold 内部才通过 CompositionLocal 提供 SnackbarHostState，
    // 在外面直接读 LocalSnackbarHostState 会触发 "no scaffold here!" 崩溃；
    // 这里自建同一实例并注入 ScaffoldState。
    val snackbarHostState = remember { SnackbarHostState() }
    val scaffoldState = rememberScaffoldState(snackbarHostState = snackbarHostState)
    val loginClient = remember(navigator, webViewNavigator) {
        LoginWebViewClient(
            navigator,
            coroutineScope,
            snackbarHostState,
            webViewNavigator
        )
    }
    val cookieDialogState = rememberDialogState()

    MyScaffold(
        scaffoldState = scaffoldState,
        topBar = {
            Toolbar(
                title = {
                    Column {
                        Text(
                            text = displayPageTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isExternalHost) {
                            Text(
                                text = currentHost,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = ExtendedTheme.colors.onTopBarSecondary,
                                style = MaterialTheme.typography.caption
                            )
                        }
                    }
                },
                navigationIcon = { BackNavigationIcon(onBackPressed = { navigator.navigateUp() }) },
                actions = {
                    val menuState = rememberMenuState()
                    ClickMenu(
                        menuContent = {
                            DropdownMenuItem(
                                onClick = {
                                    // 直接刷新 WebView，避免经 navigator 事件流时丢事件
                                    val wv = webViewState.webView
                                    if (wv?.url != null) {
                                        wv.reload()
                                    } else {
                                        webViewNavigator.loadUrl(LOGIN_URL)
                                    }
                                    dismiss()
                                }
                            ) {
                                Text(text = stringResource(id = R.string.title_refresh))
                            }
                            DropdownMenuItem(
                                onClick = {
                                    loginClient.manualComplete(webViewState.lastLoadedUrl)
                                    dismiss()
                                }
                            ) {
                                Text(text = stringResource(id = R.string.title_manual_login_complete))
                            }
                            DropdownMenuItem(
                                onClick = {
                                    cookieDialogState.show()
                                    dismiss()
                                }
                            ) {
                                Text(text = stringResource(id = R.string.title_cookie_login))
                            }
                        },
                        menuState = menuState,
                        triggerShape = CircleShape
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(id = R.string.btn_more)
                            )
                        }
                    }
                },
            )
        }
    ) { paddingValues ->
        Box {
            WebView(
                state = webViewState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                navigator = webViewNavigator,
                onCreated = {
                    it.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        setSupportZoom(true)
                        builtInZoomControls = true
                        displayZoomControls = false
                    }
                },
                client = remember(loginClient) { loginClient },
                chromeClient = remember { MyWebChromeClient(context, coroutineScope) }
            )

            if (isLoading) {
                LinearProgressIndicator(
                    progress = animatedProgress,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 粘贴 Cookie 登录：与 WebView 登录共用同一账号获取/保存流程
            PromptDialog(
                onConfirm = { pasted ->
                    val parsed = parsePastedCookie(pasted)
                    if (parsed == null) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.text_cookie_invalid),
                                duration = SnackbarDuration.Short
                            )
                        }
                    } else {
                        val (bduss, sToken) = parsed
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.text_please_wait),
                                duration = SnackbarDuration.Indefinite
                            )
                        }
                        coroutineScope.launch {
                            AccountUtil.fetchAccountFlow(
                                bduss,
                                sToken,
                                "BDUSS=$bduss; STOKEN=$sToken"
                            )
                                .catch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        context.getString(
                                            R.string.text_login_failed,
                                            it.getErrorMessage()
                                        ),
                                        duration = SnackbarDuration.Short
                                    )
                                }
                                .flowOn(Dispatchers.Main)
                                .collect { account ->
                                    AccountUtil.newAccount(account.uid, account) {
                                        if (it >= 0) {
                                            AccountUtil.switchAccount(context, it.toInt())
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    context.getString(R.string.text_login_success),
                                                    duration = SnackbarDuration.Short
                                                )
                                                delay(1500L)
                                                navigator.navigateUp()
                                            }
                                        } else {
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(
                                                    context.getString(R.string.text_database_failed_default),
                                                    duration = SnackbarDuration.Short
                                                )
                                            }
                                        }
                                    }
                                }
                        }
                    }
                },
                dialogState = cookieDialogState,
                confirmText = stringResource(id = R.string.button_sure_default),
                title = {
                    Text(
                        text = stringResource(id = R.string.title_cookie_login),
                        style = MaterialTheme.typography.subtitle1
                    )
                }
            ) {
                Text(
                    text = stringResource(id = R.string.text_cookie_login_hint),
                    style = MaterialTheme.typography.body2
                )
            }
        }
    }
}

/**
 * 支持 "BDUSS=..; STOKEN=.."、空白/换行分隔、JSON 风格 `"BDUSS":".."`，
 * 以及两个裸值（BDUSS 在前、STOKEN 在后）。
 */
internal fun parsePastedCookie(pasted: String): Pair<String, String>? {
    fun extract(name: String): String? =
        Regex("""(?i)\b$name\b["']?\s*[:=]\s*["']?([^"';,\s}]+)""")
            .find(pasted)?.groupValues?.getOrNull(1)
            ?.trim()?.trim('"', '\'')
            ?.takeIf { it.isNotEmpty() }
    val bduss = extract("BDUSS")
    val sToken = extract("STOKEN")
    if (!bduss.isNullOrEmpty() && !sToken.isNullOrEmpty()) {
        return bduss to sToken
    }
    val bare = pasted.trim().split(Regex("""[\s;]+"""))
        .map { it.trim().trim('"', '\'', ',') }
        .filter { it.isNotEmpty() && !it.contains("=") }
    if (bduss.isNullOrEmpty() && sToken.isNullOrEmpty() && bare.size == 2) {
        return bare[0] to bare[1]
    }
    return null
}

class LoginWebViewClient(
    nativeNavigator: DestinationsNavigator? = null,
    val coroutineScope: CoroutineScope,
    val snackbarHostState: SnackbarHostState,
    val webViewNavigator: WebViewNavigator,
) : MyWebViewClient(nativeNavigator) {
    private var isLoadingAccount = false
    // 记录进行中的账号获取任务，手动完成时可取消卡住的任务
    private var fetchJob: Job? = null
    // 每个 BDUSS 最多自动尝试 3 次（临时失败后重新登录可重试）
    private val attemptCounts = mutableMapOf<String, Int>()

    override fun injectCookies(url: String) {}

    override fun onPageFinished(view: WebView, url: String?) {
        super.onPageFinished(view, url)
        if (url == null) {
            return
        }
        if (isLoadingAccount) {
            return
        }
        val host = url.toUri().host.orEmpty().lowercase()
        val isTiebaHost = host == "tieba.baidu.com" ||
            host.endsWith(".tieba.baidu.com") ||
            host == "tiebac.baidu.com"
        if (!isTiebaHost) {
            return
        }
        completeLogin(url, manual = false, view = view)
    }

    // 手动完成：绕过贴吧页面判定与每 BDUSS 次数上限，用户点击即认为登录完成
    fun manualComplete(currentUrl: String?) {
        if (isLoadingAccount) {
            fetchJob?.cancel()
            fetchJob = null
            isLoadingAccount = false
        }
        if (!completeLogin(currentUrl, manual = true, view = null)) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.text_login_not_detected),
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    private fun completeLogin(
        url: String?,
        manual: Boolean,
        view: WebView?,
    ): Boolean {
        if (isLoadingAccount) {
            return false
        }
        // 合并多个 host 的 Cookie jar：BDUSS/STOKEN 属于 .baidu.com，
        // 返回它们的 host 随落地页不同而不同；同名 Cookie 保留第一个非空值
        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()
        val cookieParts = listOfNotNull(
            url?.let { cookieManager.getCookie(it) },
            cookieManager.getCookie("https://tieba.baidu.com/"),
            cookieManager.getCookie("https://www.baidu.com/"),
            cookieManager.getCookie("https://passport.baidu.com/"),
            cookieManager.getCookie("https://wappass.baidu.com/"),
        ).flatMap { it.split(";") }.map { it.trim() }
            .filter { it.contains("=") && it.substringAfter("=").isNotEmpty() }
            .distinctBy { it.substringBefore("=").uppercase() }
        if (cookieParts.isEmpty()) {
            return false
        }
        val cookieStr = cookieParts.joinToString("; ")
        val cookies = parseCookie(cookieStr).mapKeys { it.key.uppercase() }
        val bduss = cookies["BDUSS"]
        val sToken = cookies["STOKEN"]
        val baiduId = cookies["BAIDUID"]
        if (bduss.isNullOrEmpty() || sToken.isNullOrEmpty()) {
            return false
        }
        if (!manual) {
            val attempts = (attemptCounts[bduss] ?: 0) + 1
            if (attempts > 3) {
                return false
            }
            attemptCounts[bduss] = attempts
        }
        isLoadingAccount = true
        val bdussId = bduss
        val sTokenValue = sToken
        if (!baiduId.isNullOrEmpty() && ClientUtils.baiduId.isNullOrEmpty()) {
            coroutineScope.launch {
                ClientUtils.saveBaiduId(context, baiduId)
            }
        }
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                context.getString(R.string.text_please_wait),
                duration = SnackbarDuration.Indefinite
            )
        }
        fetchJob = coroutineScope.launch {
            AccountUtil.fetchAccountFlow(bdussId, sTokenValue, cookieStr)
                .catch {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            context.getString(
                                R.string.text_login_failed,
                                it.getErrorMessage()
                            ), duration = SnackbarDuration.Short
                        )
                    }
                    view?.let { v ->
                        if (v.url != null) v.loadUrl(LOGIN_URL) else webViewNavigator.loadUrl(LOGIN_URL)
                    } ?: webViewNavigator.loadUrl(LOGIN_URL)
                    isLoadingAccount = false
                }
                .onCompletion { isLoadingAccount = false }
                .flowOn(Dispatchers.Main)
                .collect { account ->
                    isLoadingAccount = false
                    AccountUtil.newAccount(account.uid, account) {
                        if (it >= 0) {
                            AccountUtil.switchAccount(context, it.toInt())
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.text_login_success),
                                    duration = SnackbarDuration.Short
                                )
                            }
                            coroutineScope.launch {
                                delay(1500L)
                                nativeNavigator?.navigateUp()
                            }
                        } else {
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.text_database_failed_default),
                                    duration = SnackbarDuration.Short
                                )
                            }
                            view?.let { v ->
                                if (v.url != null) v.loadUrl(LOGIN_URL) else webViewNavigator.loadUrl(LOGIN_URL)
                            } ?: webViewNavigator.loadUrl(LOGIN_URL)
                        }
                    }
                }
        }
        return true
    }
}
