package ai.learnharness.android;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

final class AndroidAutoBackup {
    private static final String ALIAS = "learnharness-automatic-backup";
    private static final long WEEK = 7L * 24 * 60 * 60 * 1000;
    private static final long RETRY_DELAY = 15 * 60 * 1000L;
    private static final int MAX_ARCHIVE_BYTES = 25 * 1024 * 1024;
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd-HHmmss").withZone(ZoneOffset.UTC);
    private final ContentResolver resolver;
    private final SharedPreferences settings;
    private final Consumer<String> notify;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile long lastAttempt;

    AndroidAutoBackup(Context context, Consumer<String> notify) {
        this.resolver = context.getContentResolver();
        this.settings = context.getSharedPreferences("automatic-backup", Context.MODE_PRIVATE);
        this.notify = notify;
    }

    boolean enabled() { return settings.contains("folder"); }

    String summary() {
        if (!enabled()) return "Automatic backups are off.";
        return settings.getString("summary", "Automatic backups are on.");
    }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        SecretKey saved = (SecretKey) keyStore.getKey(ALIAS, null);
        if (saved != null || !create) return saved;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    void enable(Uri folder, String password, int flags) throws Exception {
        if (!DocumentsContract.isTreeUri(folder) || (flags & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0) {
            throw new IOException("Choose a writable Android document folder.");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] encrypted = cipher.doFinal(password.getBytes(StandardCharsets.UTF_8));
        String previous = settings.getString("folder", null);
        resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        boolean saved = settings.edit().clear().putString("folder", folder.toString())
            .putString("password", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("nonce", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
            .putString("summary", "Automatic backups are on.").commit();
        if (!saved) throw new IOException("Could not save backup settings");
        if (previous != null && !previous.equals(folder.toString())) release(previous);
        lastAttempt = 0;
    }

    void disable() {
        String folder = settings.getString("folder", null);
        settings.edit().clear().apply();
        if (folder != null) release(folder);
    }

    private void release(String folder) {
        try { resolver.releasePersistableUriPermission(Uri.parse(folder), Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
        catch (SecurityException ignored) { }
    }

    void runIfDue(boolean force) {
        String folder = settings.getString("folder", null);
        long now = System.currentTimeMillis();
        if (folder == null || !RuntimeService.ready || RuntimeService.token == null || (!force
                && (now - settings.getLong("last", 0) < WEEK || now - lastAttempt < RETRY_DELAY))
                || !running.compareAndSet(false, true)) return;
        lastAttempt = now;
        String origin = RuntimeService.origin;
        String token = RuntimeService.token;
        new Thread(() -> {
            String message = "Automatic backup failed. Check the chosen folder or try again.";
            try {
                SecretKey saved = key(false);
                if (saved == null) throw new IOException("Backup password unavailable");
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE, saved, new GCMParameterSpec(128, Base64.decode(settings.getString("nonce", ""), Base64.NO_WRAP)));
                String password = new String(cipher.doFinal(Base64.decode(settings.getString("password", ""), Base64.NO_WRAP)), StandardCharsets.UTF_8);
                byte[] archive = download(origin, token, password);
                if (!folder.equals(settings.getString("folder", null))) return;
                save(Uri.parse(folder), archive);
                long completed = System.currentTimeMillis();
                if (folder.equals(settings.getString("folder", null))) {
                    message = "Last automatic backup saved " + FILE_DATE.format(Instant.ofEpochMilli(completed)).substring(0, 10) + " (UTC).";
                    settings.edit().putLong("last", completed).apply();
                }
            } catch (Exception ignored) { /* Show an actionable status without exposing the filename or password. */ }
            finally {
                running.set(false);
                if (folder.equals(settings.getString("folder", null))) {
                    settings.edit().putString("summary", message).apply();
                    notify.accept(message);
                }
            }
        }, "learnharness-backup").start();
    }

    private static byte[] download(String origin, String token, String password) throws Exception {
        HttpURLConnection export = connection(origin + "/api/backup", token);
        String path;
        try {
            export.setRequestMethod("POST");
            export.setDoOutput(true);
            export.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            byte[] body = ("operation=export&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            export.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = export.getOutputStream()) { output.write(body); }
            if (export.getResponseCode() != 200) throw new IOException("Backup generation failed");
            try (InputStream input = export.getInputStream()) {
                path = new JSONObject(new String(input.readNBytes(8192), StandardCharsets.UTF_8)).getString("downloadUrl");
            }
        } finally { export.disconnect(); }
        if (!path.matches("/api/backup\\?download=[a-f0-9]{64}")) throw new IOException("Invalid local backup reference");
        HttpURLConnection fetch = connection(origin + path, token);
        try {
            if (fetch.getResponseCode() != 200 || fetch.getContentLengthLong() > MAX_ARCHIVE_BYTES) throw new IOException("Backup not available");
            try (InputStream input = fetch.getInputStream()) {
                byte[] archive = input.readNBytes(MAX_ARCHIVE_BYTES + 1);
                if (archive.length == 0 || archive.length > MAX_ARCHIVE_BYTES) throw new IOException("Invalid backup size");
                return archive;
            }
        } finally { fetch.disconnect(); }
    }

    private static HttpURLConnection connection(String url, String token) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("Cookie", "lh_android=" + token);
        return connection;
    }

    private void save(Uri tree, byte[] archive) throws IOException {
        Uri folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        String filename = "learnharness-auto-" + FILE_DATE.format(Instant.now()) + ".lhbackup";
        Uri document = DocumentsContract.createDocument(resolver, folder, "application/octet-stream", filename);
        if (document == null) throw new IOException("Could not create the backup file");
        boolean saved = false;
        try {
            try (OutputStream output = resolver.openOutputStream(document, "wt")) {
                if (output == null) throw new IOException("Could not save the backup file");
                output.write(archive);
            }
            saved = true;
        } finally {
            if (!saved) DocumentsContract.deleteDocument(resolver, document);
        }
    }
}
