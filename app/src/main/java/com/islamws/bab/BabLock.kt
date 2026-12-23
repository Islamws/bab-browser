package com.islamws.bab

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/**
 * The phone's own lock in front of private tabs and saved passwords: the
 * fingerprint or face, with the PIN, pattern or password as the way round.
 * Only asked where he switched it on, and only on a phone that has a lock.
 */
object BabLock {

    /** True when the phone has a screen lock to ask for. */
    fun available(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure
    } catch (e: Throwable) {
        false
    }

    /**
     * Asks, then calls [ok] or [no]. With no lock on the phone there is
     * nothing to ask, so it lets him through.
     */
    fun ask(activity: AppCompatActivity, title: String, ok: () -> Unit, no: () -> Unit) {
        if (!available(activity)) {
            ok()
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()
                prompt.authenticate(CancellationSignal(), activity.mainExecutor, callback(ok, no))
                return
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                val prompt = BiometricPrompt.Builder(activity)
                    .setTitle(title)
                    .setDeviceCredentialAllowed(true)
                    .build()
                prompt.authenticate(CancellationSignal(), activity.mainExecutor, callback(ok, no))
                return
            }
            // Android 8 and 9: the phone's own unlock screen.
            val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            @Suppress("DEPRECATION")
            val intent = keyguard.createConfirmDeviceCredentialIntent(title, null)
            if (intent == null) {
                ok()
                return
            }
            var launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>? = null
            launcher = activity.activityResultRegistry.register(
                "bab_lock_" + System.nanoTime(),
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                launcher?.unregister()
                if (result.resultCode == android.app.Activity.RESULT_OK) ok() else no()
            }
            launcher.launch(intent)
        } catch (e: Throwable) {
            CrashLog.record(activity, "asking for the phone's lock", e)
            no()
        }
    }

    private fun callback(ok: () -> Unit, no: () -> Unit) = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = ok()
        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = no()
    }
}
