package uk.gleissner.webstarter;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.widget.Toast;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;

final class OfflineVoice {
    static final int PERMISSION = 71;
    static final int IMPORT_MODEL = 72;
    static final String[] LANGUAGES = {
        "English", "Español", "Français", "Deutsch", "Italiano", "Polski", "Português", "Nederlands"
    };
    private static final String[] MODELS = {
        "vosk-model-small-en-us-0.15", "vosk-model-small-es-0.42", "vosk-model-small-fr-0.22",
        "vosk-model-small-de-0.15", "vosk-model-small-it-0.22", "vosk-model-small-pl-0.22",
        "vosk-model-small-pt-0.3", "vosk-model-small-nl-0.22"
    };
    private static final String[] HASHES = {
        "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
        "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f",
        "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad",
        "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43",
        "9ec65e75861d1c6c2e457cccd932705340dcdf233f5b239f00733b4de0bf3267",
        "c4cd16498ea544f446f9e9a55cbd602b71cfe5a2b6f2b0834d81e1b6fce15f0d",
        "6e1ce909032e1afa7a88e68a3d628ecafff302bdf195befab308826c395e93b7",
        "039811c3b829de64e4f123a9f684a53784005b212a346ac0b899dc7efce2ed0a"
    };
    private final Main activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService audioWorker = Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<Model> warmModel;
    private int warmLanguage = -1;
    private boolean startOnResume;
    private AlertDialog dialog;
    private Capture capture;
    private int language;
    private int generation;
    private boolean foreground;

    OfflineVoice(Main activity) {
        this.activity = activity;
    }

    void resume() {
        foreground = true;
        int selected = activity.getPreferences(0).getInt("offlineLanguage", 0);
        if (selected == 0 || modelDirectory(selected).isDirectory()) warm(selected);
        if (startOnResume) {startOnResume = false; startCapture();}
    }

    void pause() {
        foreground = false;
        stop();
    }

    void destroy() {
        stop();
        retireModel(warmModel);
        audioWorker.shutdown();
        worker.shutdown();
    }

    private File modelDirectory(int selected) {
        return new File(activity.getFilesDir(), MODELS[selected]);
    }

    private void retireModel(java.util.concurrent.Future<Model> future) {
        if (future == null) return;
        audioWorker.execute(() -> {
            try { future.get().close(); }
            catch (java.util.concurrent.ExecutionException e) { /* No model to close. */ }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
    }

    private java.util.concurrent.Future<Model> warm(int selected) {
        if (selected == warmLanguage && warmModel != null) return warmModel;
        retireModel(warmModel);
        warmLanguage = selected;
        File directory = modelDirectory(selected);
        warmModel = worker.submit(() -> {
            if (selected == 0 && !directory.isDirectory()) installModel(directory, selected, activity, null);
            return new Model(directory.getAbsolutePath());
        });
        return warmModel;
    }

    void select(int choice) {
        language = choice;
        if (choice == 0 || modelDirectory(choice).isDirectory()) {
            askForMicrophone();
            return;
        }
        new AlertDialog.Builder(activity).setTitle("Set up " + LANGUAGES[choice])
            .setMessage("Download or import " + MODELS[choice] + ".zip once. Recognition runs offline.")
            .setPositiveButton("Download", (d, w) -> prepare(null))
            .setNeutralButton("Import ZIP", (d, w) -> importPicker())
            .setNegativeButton("Cancel", null).show();
    }

    private void importPicker() {
        android.content.Intent picker = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*");
        try { activity.startActivityForResult(picker, IMPORT_MODEL); }
        catch (android.content.ActivityNotFoundException e) { message("No document picker installed."); }
    }

    void importModel(int selected, android.net.Uri uri) {
        language = selected;
        prepare(uri);
    }

    private void prepare(android.net.Uri uri) {
        File destination = modelDirectory(language);
        int selected = language;
        int token = ++generation;
        String title = selected == 0 || uri != null ? "Preparing offline model" : "Downloading speech model";
        dialog = new AlertDialog.Builder(activity).setTitle(title)
            .setMessage("You can start recording after the model is ready.")
            .setNegativeButton("Cancel", (d,w) -> stop()).setOnCancelListener(d -> stop()).show();
        worker.execute(() -> {
            boolean success;
            try {
                installModel(destination, selected, activity, uri);
                success = true;
            } catch (Exception e) { success = false; }
            boolean installed = success;
            activity.runOnUiThread(() -> {
                if (token != generation || !foreground) return;
                dismiss();
                if (installed) askForMicrophone();
                else message(selected == 0 ? "Could not unpack the English model. Check free space."
                    : "Could not prepare the model. Check your connection and free space.");
            });
        });
    }

    private static void installModel(File destination, int selected, Main activity, android.net.Uri uri) throws Exception {
        if (destination.isDirectory()) return;
        File parent = destination.getParentFile();
        File zip = File.createTempFile("voice-", ".zip", parent);
        File staging = new File(parent, zip.getName() + ".unpacked");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (uri != null) {
                try (InputStream in = activity.getContentResolver().openInputStream(uri);
                     OutputStream out = new FileOutputStream(zip)) {
                    if (in == null) throw new IOException("Cannot read model ZIP");
                    copy(in, out, 64L * 1024 * 1024, digest);
                }
            } else if (selected == 0) {
                try (InputStream in = activity.getAssets().open(MODELS[selected] + ".zip");
                     OutputStream out = new FileOutputStream(zip)) {
                    copy(in, out, 64L * 1024 * 1024, digest);
                }
            } else {
                URL url = new URL("https://alphacephei.com/vosk/models/" + MODELS[selected] + ".zip");
                HttpsURLConnection connection = (HttpsURLConnection)url.openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);
                connection.setInstanceFollowRedirects(false);
                try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(zip)) {
                    copy(in, out, 64L * 1024 * 1024, digest);
                } finally { connection.disconnect(); }
            }
            StringBuilder hex = new StringBuilder();
            for (byte value : digest.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            if (!HASHES[selected].equals(hex.toString())) throw new IOException("Model checksum");
            if (!staging.mkdir()) throw new IOException("Create model staging directory");
            String prefix = staging.getCanonicalPath() + File.separator;
            long remaining = 192L * 1024 * 1024;
            try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
                ZipEntry entry;
                while ((entry = in.getNextEntry()) != null) {
                    File output = new File(staging, entry.getName());
                    if (!output.getCanonicalPath().startsWith(prefix)) throw new IOException("Model path");
                    File folder = entry.isDirectory() ? output : output.getParentFile();
                    if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Model directory");
                    if (!entry.isDirectory()) try (OutputStream out = new FileOutputStream(output)) {
                        remaining -= copy(in, out, remaining, null);
                    }
                }
            }
            File model = new File(staging, MODELS[selected]);
            if (!model.isDirectory() || !model.renameTo(destination)) throw new IOException("Install model");
        } finally {
            zip.delete();
            remove(staging);
        }
    }

    private static long copy(InputStream in, OutputStream out, long limit, MessageDigest digest) throws IOException {
        byte[] buffer = new byte[32768];
        long total = 0;
        for (int n; (n = in.read(buffer)) != -1;) {
            total += n;
            if (total > limit || Thread.currentThread().isInterrupted()) throw new IOException("Model size or cancellation");
            if (digest != null) digest.update(buffer, 0, n);
            out.write(buffer, 0, n);
        }
        return total;
    }

    private static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }

    private void askForMicrophone() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            startCapture();
        else activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION);
    }

    void permissionResult(boolean granted) {
        if (!granted) {
            message("Microphone permission is needed for voice input.");
        } else if (foreground) {
            startCapture();
        } else {
            startOnResume = true;
        }
    }

    private void startCapture() {
        if (!foreground || capture != null) return;
        int token = ++generation;
        Capture current = new Capture(token, warm(language));
        capture = current;
        dialog = new AlertDialog.Builder(activity).setTitle("Opening microphone…")
            .setMessage("Wait for Speak now.")
            .setIcon(activity.getResources().getIdentifier("microphone", "drawable", activity.getPackageName()))
            .setNegativeButton("Cancel", (d,w) -> stop())
            .setNeutralButton("Edit first", null)
            .setOnCancelListener(d -> stop()).show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            current.editFirst = !current.editFirst;
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(current.editFirst ? "Open automatically" : "Edit first");
        });
        audioWorker.execute(current);
    }

    private static AudioRecord openRecorder() throws IOException {
        for (int source : new int[]{MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION}) {
            for (int rate : new int[]{16000, 48000}) {
                int minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
                if (minimum <= 0) continue;
                AudioRecord recorder = null;
                try {
                    recorder = new AudioRecord(source, rate, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, Math.max(minimum, rate / 5));
                    if (recorder.getState() == AudioRecord.STATE_INITIALIZED) {
                        recorder.startRecording();
                        if (recorder.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) return recorder;
                    }
                } catch (SecurityException e) {
                    if (recorder != null) recorder.release();
                    throw e;
                } catch (IllegalArgumentException | IllegalStateException ignored) {
                    // Try the next source or sample rate.
                }
                if (recorder != null) recorder.release();
            }
        }
        throw new IOException("No microphone input format available");
    }

    private static String field(String result, String name) {
        try { return new JSONObject(result).optString(name).trim(); }
        catch (Exception e) { return ""; }
    }

    private final class Capture implements Runnable {
        final int token;
        final java.util.concurrent.Future<Model> future;
        volatile boolean cancelled;
        volatile boolean editFirst;

        Capture(int token, java.util.concurrent.Future<Model> future) {
            this.token = token;
            this.future = future;
        }

        @Override public void run() {
            String transcript = "";
            String failure = null;
            Recognizer recognizer = null;
            AudioRecord recorder = null;
            try {
                if (cancelled) return;
                recorder = openRecorder();
                int rate = recorder.getSampleRate();
                short[] pcm = new short[rate / 20];
                short[] buffered = new short[rate * 20];
                int bufferedCount = 0;
                int peak = 0;
                long end = SystemClock.elapsedRealtime() + 18000;
                long feedback = 0;
                activity.runOnUiThread(() -> {
                    if (token == generation && dialog != null) {
                        dialog.setTitle("Speak now");
                        dialog.setMessage("Say a website, a search, or “menu for” and a restaurant name.");
                    }
                });
                while (!cancelled && SystemClock.elapsedRealtime() < end) {
                    int count = recorder.read(pcm, 0, pcm.length, AudioRecord.READ_NON_BLOCKING);
                    if (count < 0) throw new IOException("Audio input read failed: " + count);
                    if (count == 0) {
                        SystemClock.sleep(12);
                        continue;
                    }
                    for (int i = 0; i < count; i++) peak = Math.max(peak, Math.abs((int)pcm[i]));
                    if (recognizer == null && future.isDone()) {
                        recognizer = new Recognizer(future.get(), rate);
                        if (bufferedCount > 0 && recognizer.acceptWaveForm(buffered, bufferedCount))
                            transcript = field(recognizer.getResult(), "text");
                    }
                    if (recognizer == null) {
                        if (bufferedCount + count > buffered.length) break;
                        System.arraycopy(pcm, 0, buffered, bufferedCount, count);
                        bufferedCount += count;
                        continue;
                    }
                    if (!transcript.isEmpty()) break;
                    if (recognizer.acceptWaveForm(pcm, count)) {
                        transcript = field(recognizer.getResult(), "text");
                        if (!transcript.isEmpty()) break;
                    }
                    long now = SystemClock.elapsedRealtime();
                    if (now >= feedback) {
                        String partial = field(recognizer.getPartialResult(), "partial");
                        if (!partial.isEmpty()) activity.runOnUiThread(() -> {
                            if (token == generation && dialog != null) dialog.setMessage(partial);
                        });
                        feedback = now + 200;
                    }
                }
                if (!cancelled && transcript.isEmpty() && recognizer != null)
                    transcript = field(recognizer.getFinalResult(), "text");
                if (!cancelled && transcript.isEmpty()) failure = peak < 8
                    ? "No microphone signal. Check microphone access and try again."
                    : "No words recognized. Try saying one short phrase.";
            } catch (java.util.concurrent.ExecutionException e) {
                android.util.Log.w("FreeWaveVoice", "Could not load the offline voice model", e);
                failure = "Could not load the offline model. Check free space and restart the app.";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException | LinkageError e) {
                android.util.Log.w("FreeWaveVoice", "Could not capture offline microphone audio", e);
                failure = "Could not start or read the microphone.";
            } finally {
                if (recorder != null) recorder.release();
                if (recognizer != null) recognizer.close();
            }
            String result = transcript;
            String error = failure;
            activity.runOnUiThread(() -> {
                if (cancelled || token != generation) return;
                capture = null;
                dismiss();
                if (error != null) message(error);
                else if (!result.isEmpty()) activity.finishVoice(result, editFirst);
            });
        }
    }

    private void dismiss() {
        if (dialog != null) {dialog.dismiss(); dialog = null;}
    }

    private void stop() {
        generation++;
        dismiss();
        if (capture != null) {
            capture.cancelled = true;
            capture = null;
        }
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
