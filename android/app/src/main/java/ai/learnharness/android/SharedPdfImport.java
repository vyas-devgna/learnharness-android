package ai.learnharness.android;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

final class SharedPdfImport {
    private static final int MAX_BYTES = 25 * 1024 * 1024;

    private SharedPdfImport() { }

    static void importPdf(ContentResolver resolver, Uri uri, String origin, String token) throws Exception {
        byte[] pdf;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Shared document not available");
            pdf = input.readNBytes(MAX_BYTES + 1);
        }
        if (pdf.length == 0 || pdf.length > MAX_BYTES) throw new IOException("Shared PDF is empty or too large");
        String name = getName(resolver, uri);
        String boundary = "lh-android-" + UUID.randomUUID();
        byte[] head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\"" + name
            + "\"\r\nContent-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] end = ("\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"paths\"\r\n\r\n"
            + name + "\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = (HttpURLConnection) new URL(origin + "/api/graph/import").openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setInstanceFollowRedirects(false);
            connection.setDoOutput(true);
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(180000);
            connection.setRequestProperty("Cookie", "lh_android=" + token);
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setFixedLengthStreamingMode(head.length + pdf.length + end.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(head);
                output.write(pdf);
                output.write(end);
            }
            if (connection.getResponseCode() != 200) throw new IOException("PDF request failed");
            try (InputStream input = connection.getInputStream()) {
                JSONArray results = new JSONObject(new String(input.readNBytes(65536), StandardCharsets.UTF_8)).getJSONArray("results");
                if (!results.getJSONObject(0).optBoolean("ok")) throw new IOException("PDF import failed");
            }
        } finally { connection.disconnect(); }
    }

    private static String getName(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String original = cursor.getString(0);
                if (original == null) return "shared-notes.pdf";
                String name = original.replaceAll("[\\p{Cntrl}\"/\\\\]", "_");
                if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") && name.length() <= 120) return name;
            }
        } catch (RuntimeException ignored) { }
        return "shared-notes.pdf";
    }
}
