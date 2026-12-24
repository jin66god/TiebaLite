package com.huanchengfly.tieba.post.ui.page.settings.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.huanchengfly.tieba.post.BuildConfig
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.toastShort
import com.huanchengfly.tieba.post.ui.common.theme.compose.ExtendedTheme
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.Dialog
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogNegativeButton
import com.huanchengfly.tieba.post.ui.widgets.compose.DialogPositiveButton
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.ui.widgets.compose.rememberDialogState
import com.huanchengfly.tieba.post.utils.AppUpdateInfo
import com.huanchengfly.tieba.post.utils.AppUpdateManager
import com.huanchengfly.tieba.post.utils.UpdateInstallResult
import com.huanchengfly.tieba.post.utils.appPreferences
import com.huanchengfly.tieba.post.utils.launchUrl
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import java.io.File

@Destination
@Composable
fun AboutPage(
    navigator: DestinationsNavigator,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var lastClickTime by remember { mutableLongStateOf(0L) }
    var clickCount by remember { mutableIntStateOf(0) }

    var checking by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var upToDate by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    val updateDialogState = rememberDialogState()
    val notesScrollState = rememberScrollState()

    fun startInstall(file: File) {
        when (val result = AppUpdateManager.installApk(context, file)) {
            UpdateInstallResult.Started -> errorMessage = null
            UpdateInstallResult.NeedInstallPermission -> {
                errorMessage = context.getString(R.string.app_update_permission_tip)
                AppUpdateManager.openInstallPermissionSettings(context)
            }
            is UpdateInstallResult.Failed -> errorMessage = result.message
        }
    }

    fun startDownload() {
        val info = updateInfo ?: return
        if (info.downloadUrl.isNullOrBlank()) {
            AppUpdateManager.openReleasePage(context, info.releaseUrl)
            return
        }
        val existing = AppUpdateManager.downloadedApkFile(context, info.versionName)
        if (existing.exists() && existing.length() > 0L &&
            (info.assetSize <= 0L || existing.length() == info.assetSize)
        ) {
            downloadedFile = existing
            startInstall(existing)
            return
        }
        if (downloading) return
        downloading = true
        progress = 0f
        downloadedBytes = 0L
        totalBytes = info.assetSize
        errorMessage = null
        coroutineScope.launch {
            runCatching {
                AppUpdateManager.downloadApk(context, info) { downloaded, total ->
                    downloadedBytes = downloaded
                    totalBytes = total
                    progress = if (total > 0L) {
                        (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                }
            }.onSuccess { file ->
                downloading = false
                downloadedFile = file
                progress = 1f
                startInstall(file)
            }.onFailure { throwable ->
                downloading = false
                errorMessage = context.getString(
                    R.string.app_update_download_failed,
                    throwable.message ?: throwable.javaClass.simpleName,
                )
            }
        }
    }

    fun checkForUpdate(manual: Boolean) {
        if (checking || downloading) return
        checking = true
        errorMessage = null
        coroutineScope.launch {
            runCatching { AppUpdateManager.fetchLatestRelease() }
                .onSuccess { info ->
                    checking = false
                    updateInfo = info
                    upToDate = info == null
                    downloadedFile = info?.let {
                        AppUpdateManager.downloadedApkFile(context, it.versionName)
                            .takeIf { file -> file.exists() && file.length() > 0L }
                    }
                    if (info != null) {
                        if (manual || !AppUpdateManager.isReminderDismissed(context, info.versionName)) {
                            updateDialogState.show()
                        }
                    }
                }
                .onFailure { throwable ->
                    checking = false
                    errorMessage = context.getString(
                        R.string.app_update_check_failed,
                        throwable.message ?: throwable.javaClass.simpleName,
                    )
                }
        }
    }

    LaunchedEffect(Unit) {
        checkForUpdate(manual = false)
    }

    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = stringResource(id = R.string.title_about),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.h6
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                }
            )
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.align(Alignment.Center)) {
                    Image(
                        painter = rememberDrawablePainter(
                            drawable = LocalContext.current.getDrawable(
                                R.mipmap.ic_lingtie_standard
                            )
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(100.dp)
                    )
                }
            }

            // 应用更新卡片：自动检查 + 新版本提醒 + 在线下载/安装
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .background(
                        color = ExtendedTheme.colors.text.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(id = R.string.app_update_title),
                    style = MaterialTheme.typography.subtitle1,
                    fontWeight = FontWeight.Bold,
                    color = ExtendedTheme.colors.text,
                )
                Spacer(modifier = Modifier.height(4.dp))
                val statusText = when {
                    downloading -> stringResource(
                        id = R.string.app_update_downloading,
                        (progress * 100).toInt(),
                    )
                    checking -> stringResource(id = R.string.app_update_checking)
                    errorMessage != null -> errorMessage!!
                    updateInfo != null -> stringResource(
                        id = R.string.app_update_available,
                        updateInfo!!.versionName,
                    )
                    upToDate -> stringResource(id = R.string.app_update_up_to_date)
                    else -> stringResource(id = R.string.app_update_check)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary,
                )
                if (downloading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (totalBytes > 0L) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${downloadedBytes / 1024}KB / ${totalBytes / 1024}KB",
                            style = MaterialTheme.typography.caption,
                            color = ExtendedTheme.colors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    val info = updateInfo
                    if (info != null && !downloading) {
                        val hasDownloaded = downloadedFile?.exists() == true
                        val actionText = when {
                            info.downloadUrl.isNullOrBlank() ->
                                stringResource(id = R.string.app_update_open_release)
                            hasDownloaded -> stringResource(id = R.string.app_update_install)
                            else -> stringResource(id = R.string.app_update_now)
                        }
                        TextButton(onClick = {
                            when {
                                info.downloadUrl.isNullOrBlank() ->
                                    AppUpdateManager.openReleasePage(context, info.releaseUrl)
                                hasDownloaded -> startInstall(downloadedFile!!)
                                else -> startDownload()
                            }
                        }) {
                            Text(text = actionText)
                        }
                    }
                    TextButton(
                        enabled = !checking && !downloading,
                        onClick = { checkForUpdate(manual = true) },
                    ) {
                        Text(text = stringResource(id = R.string.app_update_check))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(0.5f)
            ) {
                TextButton(
                    shape = RoundedCornerShape(100),
                    colors = ButtonDefaults.textButtonColors(
                        backgroundColor = ExtendedTheme.colors.text.copy(
                            alpha = 0.1f
                        ),
                        contentColor = ExtendedTheme.colors.text
                    ),
                    onClick = {
                        launchUrl(context, navigator, "https://github.com/jin66god/LingTie")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(id = R.string.source_code), modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(id = R.string.tip_about, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.caption,
                    color = ExtendedTheme.colors.textSecondary,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            val currentTime = System.currentTimeMillis()
                            if (currentTime - lastClickTime < 500) {
                                clickCount++
                            } else {
                                clickCount = 1
                            }
                            lastClickTime = currentTime
                            if (clickCount >= 7) {
                                clickCount = 0
                                context.appPreferences.showExperimentalFeatures =
                                    !context.appPreferences.showExperimentalFeatures
                                if (context.appPreferences.showExperimentalFeatures) {
                                    context.toastShort(R.string.toast_experimental_features_enabled)
                                } else {
                                    context.toastShort(R.string.toast_experimental_features_disabled)
                                }
                            }
                        }
                    )
                )
            }
            Spacer(modifier = Modifier.height(48.dp))
        }
    }

    // 发现新版本时的提醒弹窗
    val infoForDialog = updateInfo
    Dialog(
        dialogState = updateDialogState,
        onDismiss = {
            infoForDialog?.let { AppUpdateManager.dismissReminder(context, it.versionName) }
        },
        title = {
            Text(
                text = stringResource(
                    id = R.string.title_dialog_update,
                    infoForDialog?.versionName ?: "",
                )
            )
        },
        buttons = {
            if (infoForDialog?.downloadUrl.isNullOrBlank()) {
                DialogPositiveButton(text = stringResource(R.string.app_update_open_release)) {
                    AppUpdateManager.openReleasePage(
                        context,
                        infoForDialog?.releaseUrl ?: "https://github.com/jin66god/LingTie/releases/latest",
                    )
                }
            } else {
                DialogPositiveButton(text = stringResource(R.string.app_update_now)) {
                    val file = downloadedFile
                    if (file != null && file.exists()) startInstall(file) else startDownload()
                }
            }
            DialogNegativeButton(
                text = stringResource(R.string.button_later),
                onClick = {
                    infoForDialog?.let { AppUpdateManager.dismissReminder(context, it.versionName) }
                },
            )
        }
    ) {
        Text(
            text = infoForDialog?.releaseNotes?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.app_update_notes_empty),
            style = MaterialTheme.typography.body2,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .heightIn(max = 280.dp)
                .verticalScroll(notesScrollState),
        )
    }
}
