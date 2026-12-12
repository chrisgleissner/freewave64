package uk.gleissner.webstarter.voice

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException

/** Returns a recording [AudioRecord]. The caller must hold RECORD_AUDIO and release it. */
internal fun openRecorder(): AudioRecord {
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
