package uk.gleissner.webstarter.voice

import android.content.Context
import android.net.Uri
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection

/** Verifies and unpacks speech models from the APK, a download or an imported ZIP. */
internal class ModelInstaller(private val context: Context) {
    fun directory(model: SpeechModel) = File(context.filesDir, model.name)

    /** Installs [model] unless it is present. Blocks, so call it off the main thread. */
    fun install(model: SpeechModel, uri: Uri?) {
        val destination = directory(model)
        if (destination.isDirectory) return
        val parent = destination.parentFile
        val zip = File.createTempFile("voice-", ".zip", parent)
        val staging = File(parent, zip.name + ".unpacked")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            stream(model, uri).use { input ->
                zip.outputStream().use { output -> copy(input, output, 64L * 1024 * 1024, digest) }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
            if (hash != model.hash) throw IOException("Model checksum")
            if (!staging.mkdir()) throw IOException("Create model staging directory")
            val prefix = staging.canonicalPath + File.separator
            var remaining = 192L * 1024 * 1024
            ZipInputStream(zip.inputStream().buffered()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val output = File(staging, entry.name)
                    if (!output.canonicalPath.startsWith(prefix)) throw IOException("Model path")
                    val folder = if (entry.isDirectory) output else requireNotNull(output.parentFile)
                    if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Model directory")
                    if (!entry.isDirectory) output.outputStream().use { remaining -= copy(input, it, remaining, null) }
                }
            }
            val extracted = File(staging, model.name)
            if (!extracted.isDirectory || !extracted.renameTo(destination)) throw IOException("Install model")
        } finally {
            zip.delete()
            staging.deleteRecursively()
        }
    }

    private fun stream(model: SpeechModel, uri: Uri?): InputStream {
        if (uri != null) return context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read model ZIP")
        if (model == SpeechModel.ALL[0]) return context.assets.open("${model.name}.zip")
        val connection = (URL("https://alphacephei.com/vosk/models/${model.name}.zip").openConnection() as HttpsURLConnection)
            .apply { connectTimeout = 15000; readTimeout = 15000; instanceFollowRedirects = false }
        try {
            return object : FilterInputStream(connection.inputStream) {
                override fun close() {
                    try { super.close() } finally { connection.disconnect() }
                }
            }
        } catch (error: IOException) {
            connection.disconnect()
            throw error
        }
    }

    private fun copy(input: InputStream, output: OutputStream, limit: Long, digest: MessageDigest?): Long {
        val buffer = ByteArray(32768)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count == -1) return total
            total += count
            if (total > limit) throw IOException("Model size exceeded")
            digest?.update(buffer, 0, count)
            output.write(buffer, 0, count)
        }
    }
}
