package com.example.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

sealed interface VaultAuthAvailability {
    data object Ready : VaultAuthAvailability
    data object NeedsDeviceSecuritySetup : VaultAuthAvailability
    data class Unavailable(val reasonFa: String) : VaultAuthAvailability
}

object VaultBiometricHelper {

    fun checkAvailability(context: Context): VaultAuthAvailability {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val biometricManager = BiometricManager.from(context)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            when (biometricManager.canAuthenticate(authenticators)) {
                BiometricManager.BIOMETRIC_SUCCESS -> VaultAuthAvailability.Ready
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> VaultAuthAvailability.NeedsDeviceSecuritySetup
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                    if (keyguard?.isDeviceSecure == true) {
                        VaultAuthAvailability.Ready
                    } else {
                        VaultAuthAvailability.NeedsDeviceSecuritySetup
                    }
                }
                else -> VaultAuthAvailability.Unavailable("احراز هویت امنیتی در این دستگاه در دسترس نیست.")
            }
        } else {
            val canBio = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            if (canBio == BiometricManager.BIOMETRIC_SUCCESS || keyguard?.isDeviceSecure == true) {
                VaultAuthAvailability.Ready
            } else {
                VaultAuthAvailability.NeedsDeviceSecuritySetup
            }
        }
    }

    @Suppress("DEPRECATION")
    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String, Boolean) -> Unit,
        promptTitle: String = "ورود به خزانه حساب‌ها",
        promptSubtitle: String = "برای دسترسی به رمزهای عبور رمزنگاری‌شده احراز هویت کنید"
    ) {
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
                    BiometricPrompt.ERROR_CANCELED -> "احراز هویت لغو شد. برای مشاهده خزانه قفل را باز کنید."
                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "به دلیل تلاش‌های ناموفق، احراز هویت موقتاً قفل شد. با قفل دستگاه یا کمی صبر دوباره امتحان کنید."
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> "هیچ قفل صفحه یا اثر انگشتی روی دستگاه تنظیم نشده است. ابتدا در تنظیمات گوشی قفل صفحه بسازید."
                    else -> errString.toString().ifBlank { "احراز هویت ناموفق بود." }
                }
                onError(msg, needsSetup)
            }

            override fun onAuthenticationFailed() {
                // System prompt remains open and lets user retry.
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(promptTitle)
            .setSubtitle(promptSubtitle)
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
                err.localizedMessage ?: "امکان باز کردن پنجره احراز هویت وجود ندارد.",
                checkAvailability(activity) is VaultAuthAvailability.NeedsDeviceSecuritySetup
            )
        }
    }

    fun openDeviceSecuritySettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                putExtra(
                    Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
        }
    }
}
