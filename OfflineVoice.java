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
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;

final class OfflineVoice {
    static final int PERMISSION = 71;
    private static final float SAMPLE_RATE = 16000f;
    private static final String[] MODELS = {
        "vosk-model-small-en-us-0.15", "vosk-model-small-de-0.15"
    };
    private static final String[] HASHES = {
        "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
        "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43"
    };
    private final Main activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private AlertDialog dialog;
    private Model model;
    private Recognizer recognizer;
    private SpeechService service;
    private int language;
    private int generation;
    private boolean foreground;
    private boolean finishing;
    private final StringBuilder words = new StringBuilder();

    OfflineVoice(Main activity) {
        this.activity = activity;
    }

    void resume() { foreground = true; }

    void pause() {
        foreground = false;
        stop();
    }

    void destroy() {
        stop();
        worker.shutdownNow();
    }

    private File directory() {
        return new File(activity.getFilesDir(), MODELS[language]);
    }

    void select(int choice) {
        language = choice;
        if (directory().isDirectory()) {
            askForMicrophone();
            return;
        }
        if (choice == 0) {
            prepare();
            return;
        }
        new AlertDialog.Builder(activity).setTitle("Download offline speech model")
            .setMessage("The language model uses about 40–45 MB of data. Audio stays on this device.")
            .setNegativeButton("Cancel", null).setPositiveButton("Download", (d, w) -> prepare()).show();
    }

    private void prepare() {
        File destination = directory();
        int selected = language;
        int token = ++generation;
        dialog = new AlertDialog.Builder(activity).setTitle(selected == 0 ? "Preparing English voice input" : "Downloading speech model")
            .setMessage("You can start recording after the model is ready.")
            .setNegativeButton("Cancel", (d,w) -> stop()).setOnCancelListener(d -> stop()).show();
        worker.execute(() -> {
            boolean success;
            try {
                installModel(destination, selected, activity.getAssets());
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

    private static void installModel(File destination, int selected, android.content.res.AssetManager assets) throws Exception {
        if (destination.isDirectory()) return;
        File parent = destination.getParentFile();
        File zip = File.createTempFile("voice-", ".zip", parent);
        File staging = new File(parent, zip.getName() + ".unpacked");
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (selected == 0) {
                try (InputStream in = assets.open(MODELS[selected] + ".zip");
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
            openModel();
        else activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION);
    }

    void permissionResult(boolean granted) {
        if (granted) {
            new AlertDialog.Builder(activity).setTitle("Offline voice input")
                .setMessage("Start recording when you are ready.")
                .setPositiveButton("Record", (d,w) -> openModel()).setNegativeButton("Cancel", null).show();
        } else message("Microphone permission is needed for voice input.");
    }

    private void openModel() {
        if (!foreground) return;
        int token = ++generation;
        File path = directory();
        dialog = new AlertDialog.Builder(activity).setTitle("Preparing voice input")
            .setNegativeButton("Cancel", (d,w) -> stop()).setOnCancelListener(d -> stop()).show();
        worker.execute(() -> {
            Model loaded = null;
            try { loaded = new Model(path.getAbsolutePath()); }
            catch (IOException | RuntimeException | LinkageError ignored) {}
            Model result = loaded;
            activity.runOnUiThread(() -> {
                if (token != generation || !foreground) {
                    if (result != null) result.close();
                    return;
                }
                dismiss();
                if (result == null) {message("Could not load the offline speech model."); return;}
                model = result;
                listen(token);
            });
        });
    }

    private void listen(int token) {
        words.setLength(0);
        finishing = false;
        try {
            recognizer = new Recognizer(model, SAMPLE_RATE);
            service = new SpeechService(recognizer, SAMPLE_RATE);
            dialog = new AlertDialog.Builder(activity).setTitle("Listening offline")
                .setMessage("Say a website name, address or search.")
                .setNegativeButton("Cancel", (d,w) -> stop())
                .setPositiveButton("Done", null)
                .setOnCancelListener(d -> stop()).show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!finishing && service != null) {
                    finishing = true;
                    dialog.setMessage("Finishing recognition…");
                    service.stop();
                }
            });
            if (!service.startListening(new RecognitionListener() {
                @Override public void onPartialResult(String result) {
                    if (token != generation || finishing || dialog == null) return;
                    String partial = field(result, "partial");
                    if (!partial.isEmpty()) dialog.setMessage(partial);
                }
                @Override public void onResult(String result) {
                    if (token == generation) append(result);
                }
                @Override public void onFinalResult(String result) {
                    if (token == generation) { append(result); complete(); }
                }
                @Override public void onError(Exception error) {
                    if (token == generation) {stop(); message("Could not capture microphone audio.");}
                }
                @Override public void onTimeout() {
                    if (token == generation) {
                        append(recognizer.getFinalResult());
                        complete();
                    }
                }
            }, 12000)) throw new IOException("Recording already started");
        } catch (IOException | RuntimeException | LinkageError e) {
            stop();
            message("Offline recording could not start.");
        }
    }

    private static String field(String result, String name) {
        try { return new JSONObject(result).optString(name).trim(); }
        catch (Exception e) { return ""; }
    }

    private void append(String result) {
        String text = field(result, "text");
        if (!text.isEmpty()) {
            if (words.length() > 0) words.append(' ');
            words.append(text);
        }
    }

    private void complete() {
        String phrase = words.toString();
        stop();
        if (phrase.isEmpty()) message("No speech recognized. Try again.");
        else activity.reviewVoice(phrase);
    }

    private void dismiss() {
        if (dialog != null) {dialog.dismiss(); dialog = null;}
    }

    private void stop() {
        generation++;
        dismiss();
        if (service != null) {
            service.cancel();
            service.shutdown();
            service = null;
        }
        if (recognizer != null) {recognizer.close(); recognizer = null;}
        if (model != null) {model.close(); model = null;}
    }

    private void message(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
