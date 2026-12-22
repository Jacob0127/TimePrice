package com.timeprice.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timeprice.app.ui.MainViewModel
import com.timeprice.app.ui.TimePriceApp
import com.timeprice.app.ui.theme.TimePriceTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory(application) }
    private var waitingForOverlaySettings = false
    private var projectionConsentPending = false
    private var showPermissionDisclosure by mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchProjectionConsent()
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        projectionConsentPending = false
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startCapture(result.resultCode, result.data!!)
        } else {
            viewModel.onAuthorizationCancelled("已取消屏幕捕获授权，没有读取屏幕")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TimePriceTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                TimePriceApp(
                    state = state,
                    onSaveSettings = viewModel::saveSettings,
                    onUpdatePreferences = viewModel::updatePreferences,
                    onEnableRecognition = ::requestRecognition,
                    onStopRecognition = viewModel::stopRecognition,
                    onPauseRecognition = viewModel::pauseRecognition,
                    onResumeRecognition = viewModel::resumeRecognition,
                    onHideOverlay = viewModel::hideOverlay,
                    onShowOverlay = viewModel::showOverlay,
                    onOpenPriceReadSettings = viewModel::openPriceAccessSettings,
                    onDeleteHistory = viewModel::deleteHistory,
                    onClearHistory = viewModel::clearHistory,
                    showPermissionDisclosure = showPermissionDisclosure,
                    onConfirmPermissionDisclosure = ::confirmPermissionDisclosure,
                    onCancelPermissionDisclosure = { showPermissionDisclosure = false }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        if (waitingForOverlaySettings) {
            waitingForOverlaySettings = false
            if (Settings.canDrawOverlays(this)) {
                continueAfterOverlayPermission()
            } else {
                viewModel.markWaiting("尚未授予悬浮窗权限，没有开始捕获屏幕")
            }
        }
    }

    private fun requestRecognition() {
        val current = viewModel.uiState.value.recognition.status
        if (current in setOf(
                com.timeprice.app.domain.model.RecognitionStatus.STARTING,
                com.timeprice.app.domain.model.RecognitionStatus.RUNNING,
                com.timeprice.app.domain.model.RecognitionStatus.PAUSED
            )
        ) return
        if (!viewModel.uiState.value.preferences.permissionDisclosureAccepted) {
            // An app-owned explanation always precedes the first Android
            // permission screen. Merely tapping enable changes no state and
            // opens no system page until the user confirms this dialog.
            showPermissionDisclosure = true
            return
        }
        proceedAfterPermissionDisclosure()
    }

    private fun confirmPermissionDisclosure() {
        if (!showPermissionDisclosure) return
        showPermissionDisclosure = false
        viewModel.updatePreferences { it.copy(permissionDisclosureAccepted = true) }
        proceedAfterPermissionDisclosure()
    }

    private fun proceedAfterPermissionDisclosure() {
        if (!Settings.canDrawOverlays(this)) {
            waitingForOverlaySettings = true
            viewModel.markWaiting("请先允许“显示在其他应用上层”，用于展示工时卡片")
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + packageName)
            )
            try {
                startActivity(intent)
            } catch (_: RuntimeException) {
                waitingForOverlaySettings = false
                viewModel.markWaiting("无法打开悬浮窗权限设置，请手动授予权限")
            }
            return
        }
        continueAfterOverlayPermission()
    }

    private fun continueAfterOverlayPermission() {
        if (projectionConsentPending) return
        val prefs = viewModel.uiState.value.preferences
        val needsNotification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !viewModel.uiState.value.notificationPermission && !prefs.notificationAsked
        if (needsNotification) {
            viewModel.markWaiting("请允许通知以显示暂停、停止等操作；拒绝后仍可开启，但通知可能不显示")
            viewModel.updatePreferences { it.copy(notificationAsked = true) }
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchProjectionConsent()
        }
    }

    private fun launchProjectionConsent() {
        if (projectionConsentPending) return
        projectionConsentPending = true
        viewModel.markWaiting("请在系统弹窗中允许捕获屏幕；画面只在本机识别，不保存也不上传")
        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            projectionLauncher.launch(manager.createScreenCaptureIntent())
        } catch (_: RuntimeException) {
            projectionConsentPending = false
            Toast.makeText(this, "系统无法打开屏幕授权，请稍后再试", Toast.LENGTH_SHORT).show()
            viewModel.onAuthorizationCancelled("系统无法打开屏幕授权，请稍后重试")
        }
    }
}
