package gc.cp.jsj.feature.recipe.data.remote;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Background-only image downloads and a bounded cache in the app's private cache directory. */
public final class RecipeImageStore {
    private static final long CACHE_LIMIT = 64L * 1024 * 1024;
    private static final int IMAGE_LIMIT = 8 * 1024 * 1024;
    interface Connections { HttpURLConnection open(URL url) throws IOException; }

    private final File directory;
    private final long cacheLimit;
    private final Connections connections;
    private final Object diskLock = new Object();
    private final Map<String, Object> imageLocks = new ConcurrentHashMap<>();

    public RecipeImageStore(File cacheDirectory) {
        this(new File(cacheDirectory, "recipe_images_v1"), CACHE_LIMIT,
                url -> (HttpURLConnection) url.openConnection());
    }

    RecipeImageStore(File directory, long cacheLimit, Connections connections) {
        this.directory = directory; this.cacheLimit = cacheLimit; this.connections = connections;
    }

    public byte[] load(String url) throws IOException {
        if (!RecipeImageUrls.allowed(url)) throw new IOException("Unsupported recipe image URL");
        String key = key(url);
        synchronized (imageLocks.computeIfAbsent(key, ignored -> new Object())) {
            File entry = new File(directory, key);
            synchronized (diskLock) {
                if (entry.isFile() && entry.length() > 0 && entry.length() <= IMAGE_LIMIT) {
                    try {
                        byte[] bytes = Files.readAllBytes(entry.toPath());
                        entry.setLastModified(System.currentTimeMillis());
                        return bytes;
                    } catch (IOException ignored) { entry.delete(); }
                }
            }
            byte[] bytes = download(new URL(url), 0);
            synchronized (diskLock) {
                // Cache failures must not prevent a successfully downloaded image from showing.
                try { save(entry, bytes); } catch (IOException ignored) { }
            }
            return bytes;
        }
    }

    public void discard(String url) {
        synchronized (diskLock) { new File(directory, key(url)).delete(); }
    }

    private byte[] download(URL url, int redirects) throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new IOException("Image request cancelled");
        HttpURLConnection connection = connections.open(url);
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "image/webp,image/*");
        try {
            int status = connection.getResponseCode();
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                String location = connection.getHeaderField("Location");
                if (location == null || redirects >= 3) throw new IOException("Invalid image redirect");
                URL target = new URL(url, location);
                if (!RecipeImageUrls.allowed(target.toString())) throw new IOException("Unsupported image redirect");
                return download(target, redirects + 1);
            }
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("Image HTTP " + status);
            String type = connection.getContentType();
            if (type == null || !type.regionMatches(true, 0, "image/", 0, 6)) {
                throw new IOException("Image response has an unexpected content type");
            }
            if (connection.getContentLengthLong() > IMAGE_LIMIT) throw new IOException("Image is too large");
            try (var input = connection.getInputStream(); var output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("Image request cancelled");
                    if (output.size() + count > IMAGE_LIMIT) throw new IOException("Image is too large");
                    output.write(buffer, 0, count);
                }
                if (output.size() == 0) throw new IOException("Image response is empty");
                return output.toByteArray();
            }
        } finally { connection.disconnect(); }
    }

    private void save(File entry, byte[] bytes) throws IOException {
        if (bytes.length > cacheLimit) return;
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create image cache");
        File temporary = File.createTempFile("image-", ".tmp", directory);
        try {
            Files.write(temporary.toPath(), bytes);
            Files.move(temporary.toPath(), entry.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { temporary.delete(); }
        File[] files = directory.listFiles(file -> file.isFile() && !file.getName().endsWith(".tmp"));
        if (files == null) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        long total = 0;
        for (File file : files) total += file.length();
        for (File file : files) {
            if (total <= cacheLimit) break;
            if (file.equals(entry)) continue;
            long length = file.length();
            if (file.delete()) total -= length;
        }
    }

    private static String key(String url) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder value = new StringBuilder();
            for (byte b : digest) value.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            return value.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
