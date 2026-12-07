package gc.cp.jsj.crypto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** GZIP plus the reference project's position-shifted 64-character alphabet. */
public final class GzipCustomCodec {
    private static final String STANDARD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    private static final int MAX_DECOMPRESSED_BYTES = 4 * 1024 * 1024;
    private final String alphabet;
    private final int[] reverse = new int[128];

    public GzipCustomCodec(String alphabet) {
        if (alphabet.length() != 64) throw new IllegalArgumentException("Invalid alphabet length");
        Arrays.fill(reverse, -1);
        for (int i = 0; i < 64; i++) {
            char c = alphabet.charAt(i);
            if (c >= reverse.length || reverse[c] >= 0) throw new IllegalArgumentException("Invalid alphabet");
            reverse[c] = i;
        }
        this.alphabet = alphabet;
    }

    public String encode(String json) throws IOException {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        }
        String base64 = Base64.getEncoder().withoutPadding().encodeToString(compressed.toByteArray());
        StringBuilder encoded = new StringBuilder(base64.length());
        for (int i = 0; i < base64.length(); i++) {
            encoded.append(alphabet.charAt((STANDARD.indexOf(base64.charAt(i)) + i) % 64));
        }
        return encoded.toString();
    }

    public String decode(String encoded) throws IOException {
        if (encoded == null || encoded.length() < 2 || encoded.length() % 4 == 1) {
            throw new IOException("Invalid compressed response length");
        }
        StringBuilder base64 = new StringBuilder(encoded.length());
        for (int i = 0; i < encoded.length(); i++) {
            char c = encoded.charAt(i);
            if (c >= reverse.length || reverse[c] < 0) throw new IOException("Invalid compressed response character");
            base64.append(STANDARD.charAt((reverse[c] - i % 64 + 64) % 64));
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.toString());
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                byte[] buffer = new byte[8192];
                int size;
                while ((size = gzip.read(buffer)) != -1) {
                    if (output.size() + size > MAX_DECOMPRESSED_BYTES) throw new IOException("Decompressed response too large");
                    output.write(buffer, 0, size);
                }
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException error) {
            throw new IOException("Invalid compressed response encoding", error);
        }
    }
}
