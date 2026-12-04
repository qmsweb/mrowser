package com.nova.browser.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.nova.browser.download.Downloader
import java.io.File
import java.security.MessageDigest

/**
 * Checks a downloaded release APK before the user is told to install it.
 *
 * Two independent gates, both local: the file's SHA-256 against the digest GitHub published for
 * the asset (when the API supplied one), and the APK's signing certificate against the running
 * app's own — a file re-signed with another key must never be offered as an update, whatever its
 * hash claims. Anything unreadable is a failure, not a pass.
 *
 * The file is copied to the app's cache first: `PackageManager.getPackageArchiveInfo` reads a
 * path, and the DownloadManager URI is not one.
 */
object UpdateVerifier {

    sealed class Verdict {
        object Ok : Verdict()
        object DigestMismatch : Verdict()
        object SignatureMismatch : Verdict()
        object Unreadable : Verdict()
    }

    private const val TAG = "UpdateVerifier"
    private const val MAX_BYTES = 200L * 1024 * 1024

    /** Blocking; one call on a background thread, then the answer on the main one. */
    fun verify(context: Context, downloadId: Long, expectedSha256: String?): Verdict {
        val copy = copyToCache(context, downloadId) ?: return Verdict.Unreadable
        try {
            if (!expectedSha256.isNullOrBlank()) {
                val actual = sha256(copy) ?: return Verdict.Unreadable
                if (!actual.equals(expectedSha256, ignoreCase = true)) return Verdict.DigestMismatch
            }
            return if (sameSigner(context, copy)) Verdict.Ok else Verdict.SignatureMismatch
        } finally {
            copy.delete()
        }
    }

    private fun copyToCache(context: Context, downloadId: Long): File? = try {
        val uri = Downloader.contentUri(context, downloadId) ?: return null
        val target = File(context.cacheDir, "update-verify.apk")
        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { source ->
            target.outputStream().use { sink ->
                var total = 0L
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = source.read(buffer)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_BYTES) return null
                    sink.write(buffer, 0, n)
                }
            }
        }
        target
    } catch (e: Exception) {
        Log.w(TAG, "could not read the downloaded apk", e)
        null
    }

    private fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n <= 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        Log.w(TAG, "hashing failed", e)
        null
    }

    /** Same package name and same signing key as the app doing the asking. */
    private fun sameSigner(context: Context, apk: File): Boolean {
      return try {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        if (archive.packageName != context.packageName) return false
        val installed = pm.getPackageInfo(context.packageName, flags)
        signaturesOf(archive).contentEquals(signaturesOf(installed))
      } catch (e: Exception) {
        Log.w(TAG, "signature check failed", e)
        false
      }
    }

    private fun signaturesOf(info: android.content.pm.PackageInfo): ByteArray {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        // Compare the first certificate: one signer is the normal case for this app.
        return signatures?.firstOrNull()?.toByteArray() ?: ByteArray(0)
    }
}
