package com.example.whatsapp

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.accessibility.AccessibilityManager
import androidx.core.content.FileProvider
import com.example.data.local.WhatsAppDestinationEntity
import com.example.data.model.DestinationType
import com.example.data.model.NewsSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class ActiveShareStep(
    val logId: Long,
    val session: NewsSession,
    val bulletinId: String?,
    val messageText: String,
    val audioFilePath: String,
    val destinations: List<WhatsAppDestinationEntity>,
    val currentDestinationIndex: Int = 0,
    val textDispatched: Boolean = false,
    val audioDispatched: Boolean = false,
    val autoSendAttempted: Boolean = false,
    val autoSendConfirmed: Boolean = false
) {
    val currentDestination: WhatsAppDestinationEntity?
        get() = destinations.getOrNull(currentDestinationIndex)
}

class WhatsAppShareManager(private val context: Context) {

    companion object {
        const val WHATSAPP_PACKAGE = "com.whatsapp"
        const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    }

    private val _activeShareStep = MutableStateFlow<ActiveShareStep?>(null)
    val activeShareStep: StateFlow<ActiveShareStep?> = _activeShareStep.asStateFlow()

    fun isWhatsAppInstalled(packageName: String = WHATSAPP_PACKAGE): Boolean {
        return isPackageInstalled(packageName)
    }

    fun getInstalledWhatsAppPackages(): List<String> {
        return listOf(WHATSAPP_PACKAGE, WHATSAPP_BUSINESS_PACKAGE).filter { isPackageInstalled(it) }
    }

    fun getPreferredWhatsAppPackage(requested: String? = null): String? {
        if (!requested.isNullOrBlank() && isPackageInstalled(requested)) return requested
        return getInstalledWhatsAppPackages().firstOrNull()
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            true
        }.recoverCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun isAccessibilityAutoSendEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabledServices.any {
            it.resolveInfo?.serviceInfo?.packageName == context.packageName &&
                it.resolveInfo?.serviceInfo?.name == WhatsAppAutoSendAccessibilityService::class.java.name
        }
    }

    fun setActiveShareSession(step: ActiveShareStep?) {
        _activeShareStep.value = step
    }

    fun advanceToNextDestinationOrClear() {
        val current = _activeShareStep.value ?: return
        val nextIndex = current.currentDestinationIndex + 1
        if (nextIndex < current.destinations.size) {
            _activeShareStep.value = current.copy(
                currentDestinationIndex = nextIndex,
                textDispatched = false,
                audioDispatched = false,
                autoSendAttempted = false,
                autoSendConfirmed = false
            )
        } else {
            _activeShareStep.value = null
        }
    }

    fun clearActiveShareSession() {
        _activeShareStep.value = null
    }

    fun buildTextShareIntent(
        destination: WhatsAppDestinationEntity?,
        message: String,
        useAccessibilityAutoSend: Boolean,
        onAutoSendConfirmed: (() -> Unit)? = null
    ): Intent? {
        val pkg = getPreferredWhatsAppPackage(destination?.whatsAppPackage) ?: return null

        if (useAccessibilityAutoSend && isAccessibilityAutoSendEnabled()) {
            WhatsAppAutoSendAccessibilityService.armAutoSend(onConfirmed = onAutoSendConfirmed)
        }

        val intent = if (destination?.type == DestinationType.CONTACT &&
            !destination.phoneNumber.isNullOrBlank()
        ) {
            val digits = destination.phoneNumber.filter { it.isDigit() }
            if (digits.isNotBlank()) {
                val url = "https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(message)}"
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(pkg)
                }
            } else {
                createPlainTextSendIntent(message, pkg)
            }
        } else {
            createPlainTextSendIntent(message, pkg)
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        _activeShareStep.value = _activeShareStep.value?.copy(textDispatched = true)
        return intent
    }

    fun buildAudioShareIntent(
        destination: WhatsAppDestinationEntity?,
        audioFilePath: String,
        captionText: String?,
        useAccessibilityAutoSend: Boolean,
        onAutoSendConfirmed: (() -> Unit)? = null
    ): Intent? {
        val pkg = getPreferredWhatsAppPackage(destination?.whatsAppPackage) ?: return null
        val file = File(audioFilePath)
        if (!file.exists()) return null

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        if (useAccessibilityAutoSend && isAccessibilityAutoSendEnabled()) {
            WhatsAppAutoSendAccessibilityService.armAutoSend(onConfirmed = onAutoSendConfirmed)
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            if (!captionText.isNullOrBlank()) {
                putExtra(Intent.EXTRA_TEXT, captionText)
            }
            setPackage(pkg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        _activeShareStep.value = _activeShareStep.value?.copy(audioDispatched = true)
        return intent
    }

    fun buildOpenGroupInviteIntent(destination: WhatsAppDestinationEntity): Intent? {
        val link = destination.groupInviteLink?.trim()
        if (link.isNullOrBlank()) return null
        val pkg = getPreferredWhatsAppPackage(destination.whatsAppPackage) ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse(link)).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchIntentSafely(intent: Intent?): Boolean {
        if (intent == null) return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun createPlainTextSendIntent(message: String, pkg: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage(pkg)
        }
    }
}
