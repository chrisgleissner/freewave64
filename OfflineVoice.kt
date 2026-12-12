package uk.gleissner.webstarter

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import java.io.*
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.zip.ZipInputStream
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

internal class OfflineVoice(private val activity: Main) {
    private val worker = Executors.newSingleThreadExecutor()
    private val audioWorker = Executors.newSingleThreadExecutor()
    private var warmed: Future<Model>? = null
    private var warmLanguage = -1
    private var startOnResume = false
    private var dialog: AlertDialog? = null
    private var capture: Capture? = null
    private var language = 0
    private var generation = 0
    private var foreground = false
    private var handsFree = false
    private var sessionDeadline = 0L

    fun resume() {
        foreground = true
        val selected = activity.getPreferences(0).getInt("offlineLanguage", 0)
        if (selected == 0 || directory(selected).isDirectory) warm(selected)
        if (startOnResume) {
            startOnResume = false
            startCapture()
        }
    }

    fun pause() { foreground = false; stop() }

    fun handsFreeActive() = handsFree

    fun startHandsFree() {
        if (handsFree) { stop(); return }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            message("Use Speak to open or search once to grant microphone access.")
            return
        }
        language = 0
        handsFree = true
        sessionDeadline = SystemClock.elapsedRealtime() + 300000
        activity.showHandsFree("Starting microphone · Stop")
        startCapture()
    }

    fun stopHandsFree() = stop()

    fun destroy() {
        stop()
        retire(warmed)
        audioWorker.shutdown()
        worker.shutdown()
    }

    private fun directory(index: Int) = File(activity.filesDir, models[index].name)

    private fun retire(future: Future<Model>?) {
        if (future == null) return
        audioWorker.execute {
            try { future.get().close() }
            catch (_: ExecutionException) { /* No model to close. */ }
            catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        }
    }

    private fun warm(selected: Int): Future<Model> {
        if (selected == warmLanguage) warmed?.let { return it }
        retire(warmed)
        warmLanguage = selected
        val destination = directory(selected)
        return worker.submit<Model> {
            if (selected == 0 && !destination.isDirectory) installModel(destination, selected, null)
            Model(destination.absolutePath)
        }.also { warmed = it }
    }

    fun select(choice: Int) {
        language = choice
        if (choice == 0 || directory(choice).isDirectory) {
            checkPermission()
            return
        }
        val model = models[choice]
        AlertDialog.Builder(activity).setTitle("Set up ${model.label}")
            .setMessage("Download or import ${model.name}.zip once. Recognition runs offline.")
            .setPositiveButton("Download") { _, _ -> prepare(null) }
            .setNeutralButton("Import ZIP") { _, _ -> importPicker() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun importPicker() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        try { activity.startActivityForResult(picker, IMPORT_MODEL) }
        catch (_: ActivityNotFoundException) { message("No document picker installed.") }
    }

    fun importModel(selected: Int, uri: Uri) {
        language = selected
        prepare(uri)
    }

    private fun prepare(uri: Uri?) {
        val selected = language
        val token = ++generation
        val title = if (uri == null) "Downloading speech model" else "Importing offline model"
        dialog = AlertDialog.Builder(activity).setTitle(title)
            .setMessage("This is a one-time setup for this language.")
            .setNegativeButton("Cancel") { _, _ -> stop() }.setOnCancelListener { stop() }.show()
        worker.execute {
            val installed = runCatching { installModel(directory(selected), selected, uri) }.isSuccess
            activity.runOnUiThread {
                if (token != generation || !foreground) return@runOnUiThread
                dismiss()
                if (installed) checkPermission()
                else message("Could not prepare the model. Check the ZIP or your connection and free space.")
            }
        }
    }

    private fun installModel(destination: File, selected: Int, uri: Uri?) {
        if (destination.isDirectory) return
        val model = models[selected]
        val parent = destination.parentFile
        val zip = File.createTempFile("voice-", ".zip", parent)
        val staging = File(parent, zip.name + ".unpacked")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            modelStream(model.name, selected, uri).use { input ->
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

    private fun modelStream(name: String, selected: Int, uri: Uri?): InputStream {
        if (uri != null) return activity.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read model ZIP")
        if (selected == 0) return activity.assets.open("$name.zip")
        val connection = (URL("https://alphacephei.com/vosk/models/$name.zip").openConnection() as HttpsURLConnection)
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

    private fun checkPermission() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            startCapture()
        else activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION)
    }

    fun permissionResult(granted: Boolean) {
        if (!granted) message("Microphone permission is needed for voice input.")
        else if (foreground) startCapture()
        else startOnResume = true
    }

    private fun startCapture() {
        if (!foreground || capture != null) return
        val current = Capture(++generation, warm(language), handsFree)
        capture = current
        if (handsFree) {
            audioWorker.execute(current)
            return
        }
        dialog = AlertDialog.Builder(activity).setTitle("Opening microphone…")
            .setMessage("Wait for Speak now.")
            .setIcon(activity.resources.getIdentifier("microphone", "drawable", activity.packageName))
            .setNegativeButton("Cancel") { _, _ -> stop() }.setNeutralButton("Edit first", null)
            .setOnCancelListener { stop() }.show().also { box ->
                box.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    current.editFirst = !current.editFirst
                    box.getButton(AlertDialog.BUTTON_NEUTRAL).text =
                        if (current.editFirst) "Open automatically" else "Edit first"
                }
            }
        audioWorker.execute(current)
    }

    private fun openRecorder(): AudioRecord {
        val sources = intArrayOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        for (source in sources) for (rate in intArrayOf(16000, 48000)) {
            val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minimum <= 0) continue
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, rate / 5))
                if (recorder.state == AudioRecord.STATE_INITIALIZED) {
                    recorder.startRecording()
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) return recorder
                }
            } catch (error: SecurityException) {
                recorder?.release()
                throw error
            } catch (_: IllegalArgumentException) {
                // Try the next sample rate.
            } catch (_: IllegalStateException) {
                // Try the next microphone source.
            }
            recorder?.release()
        }
        throw IOException("No microphone input format available")
    }

    private fun field(result: String, name: String): String =
        runCatching { JSONObject(result).optString(name).trim() }.getOrDefault("")

    private inner class Capture(
        private val token: Int,
        private val future: Future<Model>,
        private val wakeMode: Boolean
    ) : Runnable {
        @Volatile var cancelled = false
        @Volatile var editFirst = false

        override fun run() {
            var transcript = ""
            var failure: String? = null
            var recognizer: Recognizer? = null
            var recorder: AudioRecord? = null
            try {
                if (cancelled) return
                recorder = openRecorder()
                val rate = recorder.sampleRate
                val pcm = ShortArray(rate / 20)
                val buffered = ShortArray(rate * 20)
                var bufferedCount = 0
                var peak = 0
                val end = SystemClock.elapsedRealtime() + 18000
                var feedback = 0L
                activity.runOnUiThread {
                    if (token == generation) {
                        if (wakeMode) activity.showHandsFree("Listening for “FreeWave” · Stop")
                        else dialog?.let {
                            it.setTitle("Speak now")
                            it.setMessage("Say a website, a search, or “menu for” and a restaurant name.")
                        }
                    }
                }
                while (!cancelled && SystemClock.elapsedRealtime() < end) {
                    val count = recorder.read(pcm, 0, pcm.size, AudioRecord.READ_NON_BLOCKING)
                    if (count < 0) throw IOException("Audio input read failed: $count")
                    if (count == 0) { SystemClock.sleep(12); continue }
                    for (i in 0 until count) peak = maxOf(peak, kotlin.math.abs(pcm[i].toInt()))
                    if (recognizer == null && future.isDone) {
                        recognizer = Recognizer(future.get(), rate.toFloat())
                        if (bufferedCount > 0 && recognizer.acceptWaveForm(buffered, bufferedCount))
                            transcript = field(recognizer.result, "text")
                    }
                    val decoder = recognizer
                    if (decoder == null) {
                        if (bufferedCount + count > buffered.size) break
                        pcm.copyInto(buffered, bufferedCount, 0, count)
                        bufferedCount += count
                        continue
                    }
                    if (transcript.isNotEmpty()) break
                    if (decoder.acceptWaveForm(pcm, count)) {
                        transcript = field(decoder.result, "text")
                        if (transcript.isNotEmpty()) break
                    }
                    val now = SystemClock.elapsedRealtime()
                    if (now >= feedback) {
                        val partial = field(decoder.partialResult, "partial")
                        if (partial.isNotEmpty()) activity.runOnUiThread {
                            if (token == generation) dialog?.setMessage(partial)
                        }
                        feedback = now + 200
                    }
                }
                if (!cancelled && transcript.isEmpty()) transcript = recognizer?.let { field(it.finalResult, "text") }.orEmpty()
                if (!cancelled && !wakeMode && transcript.isEmpty()) failure = if (peak < 8)
                    "No microphone signal. Check microphone access and try again."
                else "No words recognized. Try saying one short phrase."
            } catch (error: ExecutionException) {
                Log.w("FreeWaveVoice", "Could not load the offline voice model", error)
                failure = "Could not load the offline model. Check free space and restart the app."
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (error: Exception) {
                Log.w("FreeWaveVoice", "Could not capture offline microphone audio", error)
                failure = "Could not start or read the microphone."
            } catch (error: LinkageError) {
                Log.w("FreeWaveVoice", "Could not load the native speech library", error)
                failure = "Could not start the offline voice engine."
            } finally {
                recorder?.release()
                recognizer?.close()
            }
            activity.runOnUiThread {
                if (cancelled || token != generation) return@runOnUiThread
                capture = null
                dismiss()
                val error = failure
                when {
                    error != null -> { stop(); message(error) }
                    wakeMode -> finishHandsFree(transcript)
                    transcript.isNotEmpty() -> activity.finishVoice(transcript, editFirst)
                }
            }
        }
    }

    private fun finishHandsFree(transcript: String) {
        if (!handsFree || !foreground) return
        if (SystemClock.elapsedRealtime() >= sessionDeadline) {
            stop()
            message("Hands-free session ended.")
            return
        }
        VoiceQuery.wakeCommand(transcript)?.let { command ->
            if (VoiceQuery.keyForCommand(command) in setOf("stoplistening", "stopvoice", "endhandsfree")) {
                stop()
                return
            }
            activity.finishVoice(command, false)
        }
        startCapture()
    }

    private fun dismiss() { dialog?.dismiss(); dialog = null }
    private fun stop() {
        generation++
        dismiss()
        capture?.cancelled = true
        capture = null
        if (handsFree) activity.showHandsFree(null)
        handsFree = false
    }
    private fun message(text: String) { Toast.makeText(activity, text, Toast.LENGTH_LONG).show() }

    private data class Language(val label: String, val name: String, val hash: String)

    companion object {
        const val PERMISSION = 71
        const val IMPORT_MODEL = 72
        private val models = listOf(
            Language("English", "vosk-model-small-en-us-0.15", "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
            Language("Español", "vosk-model-small-es-0.42", "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f"),
            Language("Français", "vosk-model-small-fr-0.22", "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad"),
            Language("Deutsch", "vosk-model-small-de-0.15", "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43"),
            Language("Italiano", "vosk-model-small-it-0.22", "9ec65e75861d1c6c2e457cccd932705340dcdf233f5b239f00733b4de0bf3267"),
            Language("Polski", "vosk-model-small-pl-0.22", "c4cd16498ea544f446f9e9a55cbd602b71cfe5a2b6f2b0834d81e1b6fce15f0d"),
            Language("Português", "vosk-model-small-pt-0.3", "6e1ce909032e1afa7a88e68a3d628ecafff302bdf195befab308826c395e93b7"),
            Language("Nederlands", "vosk-model-small-nl-0.22", "039811c3b829de64e4f123a9f684a53784005b212a346ac0b899dc7efce2ed0a")
        )
        @JvmField val LANGUAGES = models.map(Language::label).toTypedArray()
    }
}
