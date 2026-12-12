package uk.gleissner.webstarter.voice

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioRecord
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import uk.gleissner.webstarter.Main
import uk.gleissner.webstarter.ui.microphoneIcon

internal class OfflineVoice(private val activity: Main) {
    private val installer = ModelInstaller(activity)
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

    private fun directory(index: Int) = installer.directory(SpeechModel.ALL[index])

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
            if (selected == 0 && !destination.isDirectory) installer.install(SpeechModel.ALL[selected], null)
            Model(destination.absolutePath)
        }.also { warmed = it }
    }

    fun select(choice: Int) {
        language = choice
        if (choice == 0 || directory(choice).isDirectory) {
            checkPermission()
            return
        }
        val model = SpeechModel.ALL[choice]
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
            val installed = runCatching { installer.install(SpeechModel.ALL[selected], uri) }.isSuccess
            activity.runOnUiThread {
                if (token != generation || !foreground) return@runOnUiThread
                dismiss()
                if (installed) checkPermission()
                else message("Could not prepare the model. Check the ZIP or your connection and free space.")
            }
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
            .setIcon(activity.microphoneIcon())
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

    companion object {
        const val PERMISSION = 71
        const val IMPORT_MODEL = 72
    }
}
