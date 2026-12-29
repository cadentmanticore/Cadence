package com.cadentelite.cadence.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.cadentelite.cadence.BuildConfig
import java.security.MessageDigest

/**
 * Refuses to run a release build that was re-signed, made debuggable or has a debugger attached.
 * This raises the cost of casual modding; no on-device check can stop a determined attacker.
 */
object Integrity {
    /** Null when the app looks genuine, otherwise a short reason. */
    fun problem(context: Context): String? {
        if (BuildConfig.DEBUG) return null
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return "This copy was made debuggable."
        if (Debug.isDebuggerConnected()) return "A debugger is attached."
        val expected = BuildConfig.SIGNER_SHA256.replace(":", "").lowercase()
        // Builds without a configured signer (local or fork builds) skip the signature check.
        if (expected.isEmpty()) return null
        return if (signers(context).any { it == expected }) null else "This copy was not signed by the Cadence developer."
    }

    @Suppress("DEPRECATION")
    private fun signers(context: Context): List<String> = runCatching {
        val manager = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        signatures.orEmpty().map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }.getOrDefault(emptyList())
}
