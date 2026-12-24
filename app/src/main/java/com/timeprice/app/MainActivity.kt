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
import com.timeprice.app.recognition.PriceAccessibilityReader

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory(application) }
    private var waitingForOverlaySettings = false
    private var waitingForPriceReadSettings = false
    private var projectionConsentPending = false
    private var showPermissionDisclosure by mutableStateOf(false)
    private var showPriceReaderGuide by mutableStateOf(false)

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
                    showPriceReaderGuide = showPriceReaderGuide,
                    onConfirmPermissionDisclosure = ::confirmPermissionDisclosure,
                    onCancelPermissionDisclosure = { showPermissionDisclosure = false },
                    onOpenPriceReaderSettings = ::confirmPriceReaderGuide,
                    onSkipPriceReader = ::skipPriceReaderGuide
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        if (waitingForPriceReadSettings) {
            waitingForPriceReadSettings = false
            val ready = priceReaderReady()
            Toast.makeText(
                this,
                if (ready) "已开启时价价格读取，继续授权后优先原位覆盖"
                else "未开启价格读取，将自动回退为不遮挡原价的旁注",
                Toast.LENGTH_LONG
            ).show()
            if (!ready) viewModel.markWaiting("未开启价格读取，将使用不遮挡原价的旁注；可稍后在识别服务页开启")
            continueToSystemPermissions()
        }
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
        val prefs = viewModel.uiState.value.preferences
        if (prefs.preferInPlaceOverlay && !priceReaderReady() && !prefs.priceReaderGuideSeen) {
            showPriceReaderGuide = true
            return
        }
        continueToSystemPermissions()
    }

    private fun confirmPriceReaderGuide() {
        if (!showPriceReaderGuide) return
        showPriceReaderGuide = false
        viewModel.updatePreferences { it.copy(priceReaderGuideSeen = true) }
        waitingForPriceReadSettings = true
        viewModel.markWaiting("请在系统设置中开启“时价价格读取”；也可以返回，届时自动改用旁注")
        viewModel.refreshPermissions()
        viewModel.openPriceAccessSettings()
    }

    private fun skipPriceReaderGuide() {
        if (!showPriceReaderGuide) return
        showPriceReaderGuide = false
        viewModel.updatePreferences { it.copy(priceReaderGuideSeen = true) }
        Toast.makeText(this, "将使用不遮挡原价的旁注；可稍后在识别服务页开启价格读取", Toast.LENGTH_LONG).show()
        continueToSystemPermissions()
    }

    private fun priceReaderReady(): Boolean =
        PriceAccessibilityReader.isEnabled(this) || PriceAccessibilityReader.isConnected()

    private fun continueToSystemPermissions() {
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
