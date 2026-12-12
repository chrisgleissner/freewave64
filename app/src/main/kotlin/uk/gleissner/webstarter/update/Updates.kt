package uk.gleissner.webstarter.update

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.io.*
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.concurrent.thread
import org.json.JSONObject
import uk.gleissner.webstarter.Main

internal class Updates(private val activity: Main) {
    private var pending = false
    private var busy = false

    fun show() {
        if (busy) return
        AlertDialog.Builder(activity).setTitle("FreeWave updates")
            .setItems(arrayOf("Check for an in-place update", "Download today’s separate copy")) { _, choice ->
                checkRelease(choice == 1)
            }.setNegativeButton("Cancel", null).show()
    }

    private fun checkRelease(daily: Boolean) {
        busy = true
        val progress = AlertDialog.Builder(activity).setTitle("Checking FreeWave updates")
            .setMessage("Checking the version, integrity and publisher signature.").setCancelable(false).show()
        thread(name = "freewave-update") {
            val message = try {
                val tmp = File.createTempFile("update-", ".apk", activity.cacheDir)
                try { download(daily, tmp) } finally { tmp.delete() }
            } catch (error: Exception) {
                Log.w("FreeWaveUpdates", "Update verification failed", error)
                "Could not verify the download. Check your internet connection and try again."
            }
            activity.runOnUiThread {
                busy = false
                if (activity.isDestroyed || activity.isFinishing) return@runOnUiThread
                progress.dismiss()
                if (message != null) {
                    AlertDialog.Builder(activity).setTitle("FreeWave updates").setMessage(message)
                        .setPositiveButton("OK", null).show()
                } else {
                    pending = true
                    AlertDialog.Builder(activity).setTitle(if (daily) "Daily copy is ready" else "Update is ready")
                        .setMessage(if (daily) "This installs a separate copy with its own data."
                                    else "Android will ask you to confirm the update.")
                        .setPositiveButton("Install") { _, _ -> install() }
                        .setNegativeButton("Cancel", null).show()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun signingFlags() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
        else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun signer(apk: PackageInfo): String {
        val signatures = if (Build.VERSION.SDK_INT >= 28) apk.signingInfo?.apkContentsSigners else apk.signatures
        val signature = signatures?.singleOrNull() ?: throw IOException("Invalid signer count")
        return hex(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()))
    }

    @Suppress("DEPRECATION")
    private fun version(apk: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) apk.longVersionCode
        else apk.versionCode.toLong()

    private fun download(daily: Boolean, tmp: File): String? {
        val pm = activity.packageManager
        val installed = pm.getPackageInfo(activity.packageName, signingFlags())
        val tag = if (daily) "daily" else {
            if (activity.packageName != "uk.gleissner.webstarter" || signer(installed) != RELEASE_CERT)
                return "This copy uses a different app ID or signing key. Use the key that built it to update it, or choose today’s separate copy."
            val release = JSONObject(readText(API)).getString("tag_name")
            if (!REGULAR_TAG.matches(release)) throw IOException("Unknown release tag format")
            if (release.drop(1) == installed.versionName) return "You already have this version."
            release
        }
        val name = if (daily) "FreeWave64-daily" else "FreeWave64-${tag.drop(1)}"
        val base = "$RELEASES/download/$tag/$name"
        val checksum = readText("$base.sha256").trim().split(Regex("""\s+"""), limit = 2)[0]
        if (!CHECKSUM.matches(checksum)) throw IOException("Invalid checksum file")
        val digest = MessageDigest.getInstance("SHA-256")
        open("$base.apk").use { input -> tmp.outputStream().use { copy(input, it, MAX_APK, digest) } }
        if (checksum != hex(digest.digest())) throw IOException("Incorrect APK checksum")

        val apk = pm.getPackageArchiveInfo(tmp.absolutePath, signingFlags())
            ?: throw IOException("Unknown APK")
        if (signer(apk) != RELEASE_CERT) throw IOException("Untrusted APK signature")
        if (daily) {
            if (!DAILY_ID.matches(apk.packageName)) throw IOException("Invalid daily package")
            if (apk.packageName == installed.packageName) return "You already have today’s app ID."
        } else {
            if (apk.packageName != installed.packageName) throw IOException("Unexpected package")
            if (version(apk) <= version(installed)) return "You already have this version or a newer one."
        }
        Files.move(tmp.toPath(), File(activity.filesDir, UpdateFileProvider.APK_NAME).toPath(),
            StandardCopyOption.REPLACE_EXISTING)
        return null
    }

    private fun readText(url: String): String = open(url).use { input ->
        val output = ByteArrayOutputStream()
        copy(input, output, 65536, null)
        output.toString("UTF-8")
    }

    private fun open(path: String): InputStream {
        var url = URL(path)
        repeat(4) {
            if (url.protocol != "https" || url.host !in HOSTS) throw IOException("Unexpected download host")
            val connection = (url.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "FreeWave64")
            }
            try {
                when (val status = connection.responseCode) {
                    in 300..399 -> {
                        val location = connection.getHeaderField("Location") ?: throw IOException("Empty redirect")
                        url = URL(url, location)
                    }
                    200 -> return object : FilterInputStream(connection.inputStream) {
                        override fun close() {
                            try { super.close() } finally { connection.disconnect() }
                        }
                    }
                    else -> throw IOException("HTTP $status")
                }
            } catch (e: IOException) {
                connection.disconnect()
                throw e
            }
            connection.disconnect()
        }
        throw IOException("Too many redirects")
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }

    private fun copy(input: InputStream, output: OutputStream, limit: Int, digest: MessageDigest?) {
        val buffer = ByteArray(65536)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count == -1) return
            if (count > limit - total) throw IOException("Download exceeds limit")
            total += count
            output.write(buffer, 0, count)
            digest?.update(buffer, 0, count)
        }
    }

    fun permissionReturned() {
        if (activity.packageManager.canRequestPackageInstalls()) install()
    }

    private fun install() {
        if (!pending) return
        if (!activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity).setTitle("Allow FreeWave to open the installer?")
                .setMessage("Android requires your permission before opening the install screen.")
                .setPositiveButton("Open settings") { _, _ ->
                    try {
                        activity.startActivityForResult(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")), INSTALL_PERMISSION)
                    } catch (_: ActivityNotFoundException) { showUnavailable() }
                }.setNegativeButton("Cancel", null).show()
            return
        }
        val uri = Uri.parse("content://${activity.packageName}.updates/${UpdateFileProvider.APK_NAME}")
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, UpdateFileProvider.MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            pending = false
        } catch (_: ActivityNotFoundException) { showUnavailable() }
          catch (_: SecurityException) { showUnavailable() }
    }

    private fun showUnavailable() {
        AlertDialog.Builder(activity).setMessage("This device won’t open the Android installer from FreeWave.")
            .setPositiveButton("OK", null).show()
    }

    companion object {
        const val INSTALL_PERMISSION = 73
        private const val RELEASES = "https://github.com/chrisgleissner/freewave64/releases"
        private const val API = "https://api.github.com/repos/chrisgleissner/freewave64/releases/latest"
        private const val RELEASE_CERT = "3251c9b82861ff468331a0a61ef785d5bdaa36f0af3b6ed85c5eedb9b9e48c42"
        private const val MAX_APK = 128 * 1024 * 1024
        private val REGULAR_TAG = Regex("""v[0-9]+(?:\.[0-9]+){1,3}""")
        private val CHECKSUM = Regex("[0-9a-f]{64}")
        private val DAILY_ID = Regex("""app\.local\.a[0-9a-f]{24}""")
        private val HOSTS = setOf("github.com", "api.github.com",
            "release-assets.githubusercontent.com", "objects.githubusercontent.com")
    }
}
