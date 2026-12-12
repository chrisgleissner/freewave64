package uk.gleissner.webstarter;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class Updates {
    static final int INSTALL_PERMISSION = 73;
    private static final String RELEASES = "https://github.com/chrisgleissner/freewave64/releases";
    private static final String API = "https://api.github.com/repos/chrisgleissner/freewave64/releases/latest";
    private static final String RELEASE_CERT = "3251c9b82861ff468331a0a61ef785d5bdaa36f0af3b6ed85c5eedb9b9e48c42";
    private static final int MAX_APK = 128 * 1024 * 1024;
    private final Main activity;
    private boolean pending;
    private boolean busy;

    Updates(Main activity) { this.activity = activity; }

    void show() {
        if (busy) return;
        new AlertDialog.Builder(activity).setTitle("FreeWave updates")
            .setItems(new String[]{"Check for an in-place update", "Download today’s separate copy"},
                (dialog, choice) -> check(choice == 1))
            .setNegativeButton("Cancel", null).show();
    }

    private void check(boolean daily) {
        busy = true;
        AlertDialog progress = new AlertDialog.Builder(activity).setTitle("Checking FreeWave updates")
            .setMessage("Checking the version, integrity and publisher signature.")
            .setCancelable(false).show();
        new Thread(() -> {
            String result;
            File tmp = null;
            try {
                tmp = File.createTempFile("update-", ".apk", activity.getCacheDir());
                result = download(daily, tmp);
            } catch (Exception e) {
                android.util.Log.w("FreeWaveUpdates", "Update verification failed", e);
                result = "Could not verify the download. Check your internet connection and try again.";
            } finally { if (tmp != null) tmp.delete(); }
            String message = result;
            activity.runOnUiThread(() -> {
                busy = false;
                if (activity.isDestroyed() || activity.isFinishing()) return;
                progress.dismiss();
                if (message != null) {
                    new AlertDialog.Builder(activity).setTitle("FreeWave updates").setMessage(message)
                        .setPositiveButton("OK", null).show();
                } else {
                    pending = true;
                    new AlertDialog.Builder(activity).setTitle(daily ? "Daily copy is ready" : "Update is ready")
                        .setMessage(daily ? "This installs a separate copy with its own data."
                            : "Android will ask you to confirm the update.")
                        .setPositiveButton("Install", (d,w) -> install())
                        .setNegativeButton("Cancel", null).show();
                }
            });
        }, "freewave-update").start();
    }

    private static int signingFlags() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    private static String signer(PackageInfo apk) throws Exception {
        Signature[] signatures = Build.VERSION.SDK_INT >= 28
            ? (apk.signingInfo == null ? null : apk.signingInfo.getApkContentsSigners()) : apk.signatures;
        if (signatures == null || signatures.length != 1) throw new IOException("Invalid signer count");
        return hex(MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray()));
    }

    private static long versionCode(PackageInfo apk) {
        return Build.VERSION.SDK_INT >= 28 ? apk.getLongVersionCode() : apk.versionCode;
    }

    private String download(boolean daily, File tmp) throws Exception {
        PackageManager pm = activity.getPackageManager();
        PackageInfo installed = pm.getPackageInfo(activity.getPackageName(), signingFlags());
        String tag = "daily";
        String name = "FreeWave64-daily";
        if (!daily) {
            if (!activity.getPackageName().equals("uk.gleissner.webstarter") || !RELEASE_CERT.equals(signer(installed))) {
                return "This copy uses a different app ID or signing key. Use the key that built it to update it, or choose today’s separate copy.";
            }
            tag = new JSONObject(readText(API)).getString("tag_name");
            if (!tag.matches("v[0-9]+(?:\\.[0-9]+){1,3}")) throw new IOException("Unknown release tag format");
            if (tag.substring(1).equals(installed.versionName)) return "You already have this version.";
            name = "FreeWave64-" + tag.substring(1);
        }
        String base = RELEASES + "/download/" + tag + "/" + name;
        String checksum = readText(base + ".sha256").trim().split("\\s+", 2)[0];
        if (!checksum.matches("[0-9a-f]{64}")) throw new IOException("Invalid checksum file");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = open(base + ".apk"); OutputStream output = new FileOutputStream(tmp)) {
            copy(input, output, MAX_APK, digest);
        }
        if (!checksum.equals(hex(digest.digest()))) throw new IOException("Incorrect APK checksum");
        PackageInfo apk = pm.getPackageArchiveInfo(tmp.getAbsolutePath(), signingFlags());
        if (apk == null || !RELEASE_CERT.equals(signer(apk))) throw new IOException("Untrusted APK signature");
        if (daily) {
            if (!apk.packageName.matches("app\\.local\\.a[0-9a-f]{24}")) throw new IOException("Invalid daily package");
            if (apk.packageName.equals(installed.packageName)) return "You already have today’s app ID.";
        } else {
            if (!apk.packageName.equals(installed.packageName)) throw new IOException("Unexpected package");
            if (versionCode(apk) <= versionCode(installed)) return "You already have this version or a newer one.";
        }
        Files.move(tmp.toPath(), new File(activity.getFilesDir(), UpdateFileProvider.APK_NAME).toPath(),
            StandardCopyOption.REPLACE_EXISTING);
        return null;
    }

    private static String readText(String url) throws IOException {
        try (InputStream input = open(url); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            copy(input, output, 65536, null);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static InputStream open(String path) throws IOException {
        URL url = new URL(path);
        for (int redirect = 0; redirect < 4; redirect++) {
            String host = url.getHost();
            if (!url.getProtocol().equals("https") || !(host.equals("github.com") || host.equals("api.github.com")
                || host.equals("release-assets.githubusercontent.com") || host.equals("objects.githubusercontent.com")))
                throw new IOException("Unexpected download host");
            HttpsURLConnection connection = (HttpsURLConnection)url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("User-Agent", "FreeWave64");
            try {
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) throw new IOException("Empty redirect");
                    url = new URL(url, location);
                } else {
                    if (status != 200) throw new IOException("HTTP " + status);
                    InputStream body = connection.getInputStream();
                    return new FilterInputStream(body) {
                        @Override public void close() throws IOException {
                            try { super.close(); } finally { connection.disconnect(); }
                        }
                    };
                }
            } catch (IOException e) {
                connection.disconnect();
                throw e;
            }
            connection.disconnect();
        }
        throw new IOException("Too many redirects");
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) out.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return out.toString();
    }

    private static void copy(InputStream input, OutputStream output, int limit, MessageDigest digest)
        throws IOException {
        byte[] buffer = new byte[65536];
        int total = 0;
        for (int n; (n = input.read(buffer)) != -1;) {
            if (n > limit - total) throw new IOException("Download exceeds limit");
            total += n;
            output.write(buffer, 0, n);
            if (digest != null) digest.update(buffer, 0, n);
        }
    }

    void permissionReturned() {
        if (activity.getPackageManager().canRequestPackageInstalls()) install();
    }

    private void install() {
        if (!pending) return;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity).setTitle("Allow FreeWave to open the installer?")
                .setMessage("Android requires your permission before opening the install screen.")
                .setPositiveButton("Open settings", (d,w) -> {
                    try {
                        activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.getPackageName())), INSTALL_PERMISSION);
                    } catch (ActivityNotFoundException e) { showUnavailable(); }
                }).setNegativeButton("Cancel", null).show();
            return;
        }
        Uri uri = Uri.parse("content://" + activity.getPackageName() + ".updates/" + UpdateFileProvider.APK_NAME);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, UpdateFileProvider.MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            pending = false;
        } catch (ActivityNotFoundException | SecurityException e) { showUnavailable(); }
    }

    private void showUnavailable() {
        new AlertDialog.Builder(activity).setMessage("This device won’t open the Android installer from FreeWave.")
            .setPositiveButton("OK", null).show();
    }
}
