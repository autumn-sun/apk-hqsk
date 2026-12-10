package gc.cp.jsj.ads.demo.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import java.io.*;
import java.net.*;
import java.util.Set;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Temporary native-ad artwork only. No business headers, disk storage or extra permission. */
public final class DemoImageLoader implements AutoCloseable {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private final Set<HttpURLConnection> connections = ConcurrentHashMap.newKeySet();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean closed;

    public void load(ImageView target, String address, Consumer<String> failure) {
        if (closed || address == null || address.isBlank()) return;
        worker.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(address);
                if (!url.getProtocol().equals("https") && !url.getProtocol().equals("http")) throw new IOException("素材地址协议无效");
                if (closed) return;
                connection = (HttpURLConnection) url.openConnection(); connections.add(connection);
                connection.setConnectTimeout(6000); connection.setReadTimeout(6000);
                if (closed) return;
                int status = connection.getResponseCode();
                if (status != 200) throw new IOException("素材 HTTP " + status);
                if (connection.getContentLengthLong() > MAX_BYTES) throw new IOException("素材超过 4 MiB");
                byte[] bytes;
                try (InputStream input = connection.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8192]; int count;
                    while ((count = input.read(buffer)) != -1) {
                        if (closed) return;
                        if (data.size() + count > MAX_BYTES) throw new IOException("素材超过 4 MiB");
                        data.write(buffer, 0, count);
                    }
                    bytes = data.toByteArray();
                }
                BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("素材不是有效图片");
                options.inJustDecodeBounds = false; options.inSampleSize = 1; options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1400) options.inSampleSize *= 2;
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (bitmap == null) throw new IOException("素材图片解码失败");
                main.post(() -> { if (!closed) target.setImageBitmap(bitmap); });
            } catch (IOException | RuntimeException error) {
                main.post(() -> { if (!closed) failure.accept(error.toString()); });
            } finally {
                if (connection != null) { connections.remove(connection); connection.disconnect(); }
            }
        });
    }
    @Override public void close() {
        closed = true; worker.shutdownNow(); connections.forEach(HttpURLConnection::disconnect);
        connections.clear(); main.removeCallbacksAndMessages(null);
    }
}
