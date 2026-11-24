package com.example.ui

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.VisibleForTesting
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.components.CloudPillButton
import com.example.ui.components.CloudSurfaceCard
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Coordinates Android Keystore-backed BiometricPrompt authentication (with device PIN/pattern/passcode fallback)
 * for optional App/Sensitive Access lock. Local encrypted backup files remain separately protected by
 * user alphanumeric passphrases (PBKDF2WithHmacSHA256 + AES-256-GCM) for cross-device portability.
 */
object AppLockHelper {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val APP_LOCK_KEY_ALIAS = "it_toolkit_app_lock_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    @VisibleForTesting
    internal var keystoreCheckOverride: (() -> Boolean)? = null

    fun checkAvailability(context: Context): VaultAuthAvailability {
        return VaultBiometricHelper.checkAvailability(context)
    }

    /**
     * Provisions or verifies the Keystore AES-256-GCM key associated with app lock.
     */
    fun ensureKeystoreKeyInitialized(): Result<Unit> {
        keystoreCheckOverride?.let { override ->
            return if (override()) Result.success(Unit)
            else Result.failure(IllegalStateException("کلید امنیتی Keystore در دسترس نیست."))
        }
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(APP_LOCK_KEY_ALIAS, null) as? SecretKey
            val key = existing ?: run {
                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    APP_LOCK_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
        }
    }

    @Suppress("DEPRECATION")
    fun authenticate(
        activity: FragmentActivity,
        titleFa: String = "باز کردن قفل برنامه IT Toolkit",
        subtitleFa: String = "با اثر انگشت یا رمز عبور دستگاه احراز هویت کنید",
        onSuccess: () -> Unit,
        onError: (messageFa: String, needsDeviceSetup: Boolean) -> Unit
    ) {
        ensureKeystoreKeyInitialized()

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val needsSetup = errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                    errorCode == BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL
                val msg = when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> "احراز هویت لغو شد. برای ادامه قفل برنامه را باز کنید."
                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "به دلیل تلاش‌های ناموفق، احراز هویت موقتاً مسدود شد. از رمز دستگاه استفاده کنید."
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> "قفل صفحه یا اثر انگشت روی دستگاه تنظیم نشده است."
                    else -> errString.toString().ifBlank { "احراز هویت ناموفق بود." }
                }
                onError(msg, needsSetup)
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titleFa)
            .setSubtitle(subtitleFa)
            .setConfirmationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            builder.setDeviceCredentialAllowed(true)
        }

        runCatching {
            prompt.authenticate(builder.build())
        }.onFailure { err ->
            onError(
                err.localizedMessage ?: "امکان نمایش پنجره احراز هویت بیومتریک وجود ندارد.",
                checkAvailability(activity) is VaultAuthAvailability.NeedsDeviceSecuritySetup
            )
        }
    }
}

@Composable
fun AppLockScreenOverlay(
    authErrorMessage: String?,
    needsDeviceSetup: Boolean,
    onRequestUnlock: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .testTag("app_biometric_lock_overlay")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            CloudSurfaceCard(
                cornerRadius = 30.dp,
                elevation = 12.dp,
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "قفل برنامه",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Text(
                        text = "برنامه قفل شده است",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "برای دسترسی به ابزارها، دستورات و بخش تنظیمات بکاپ، هویت خود را با اثر انگشت یا رمز دستگاه تایید کنید.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!authErrorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = authErrorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    CloudPillButton(
                        text = "باز کردن قفل (اثر انگشت / رمز دستگاه)",
                        icon = Icons.Rounded.Fingerprint,
                        onClick = onRequestUnlock,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_unlock_btn")
                    )

                    if (needsDeviceSetup) {
                        OutlinedButton(
                            onClick = onOpenDeviceSecuritySettings,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("تنظیم قفل صفحه در گوشی")
                        }
                    }
                }
            }
        }
    }
}
