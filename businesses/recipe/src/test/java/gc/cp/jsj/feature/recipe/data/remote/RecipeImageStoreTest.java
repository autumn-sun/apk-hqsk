package gc.cp.jsj.feature.recipe.data.remote;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** HTTP responses are supplied in memory: these tests never contact the image server. */
public final class RecipeImageStoreTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private static final String FIRST = RecipeImageUrls.resolve("images/pasta.webp");
    private static final String SECOND = RecipeImageUrls.resolve("images/ramen.webp");
    private static final byte[] IMAGE = {1, 2, 3, 4};

    private static class Response extends HttpURLConnection {
        int status = 200;
        String type = "image/webp", location;
        byte[] bytes = IMAGE;
        long length = IMAGE.length;
        boolean disconnected;
        Response(URL url) { super(url); }
        @Override public void connect() { }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public int getResponseCode() { return status; }
        @Override public String getContentType() { return type; }
        @Override public long getContentLengthLong() { return length; }
        @Override public String getHeaderField(String name) { return "Location".equals(name) ? location : null; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(bytes); }
    }

    @Test public void diskCacheSurvivesStoreRecreationAndWorksWithoutNetwork() throws Exception {
        File directory = temporary.newFolder(); AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore first = new RecipeImageStore(directory, 1024, url -> { downloads.incrementAndGet(); return new Response(url); });
        assertArrayEquals(IMAGE, first.load(FIRST));
        RecipeImageStore offline = new RecipeImageStore(directory, 1024, url -> { throw new IOException("Offline"); });
        assertArrayEquals(IMAGE, offline.load(FIRST)); assertEquals(1, downloads.get());
        assertThrows(IOException.class, () -> offline.load(SECOND));
    }

    @Test public void cacheEvictsOldImagesWithinTheLimitAndCanRedownloadThem() throws Exception {
        File directory = temporary.newFolder(); AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore store = new RecipeImageStore(directory, 6, url -> { downloads.incrementAndGet(); return new Response(url); });
        store.load(FIRST); store.load(SECOND);
        assertEquals(1, directory.listFiles().length);
        store.load(SECOND); assertEquals(2, downloads.get());
        store.load(FIRST); assertEquals(3, downloads.get());
        assertEquals(1, directory.listFiles().length);
    }

    @Test public void simultaneousRequestsForOneUrlShareTheDownload() throws Exception {
        AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore store = new RecipeImageStore(temporary.newFolder(), 1024, url -> { downloads.incrementAndGet(); return new Response(url); });
        ExecutorService workers = Executors.newFixedThreadPool(2); CountDownLatch start = new CountDownLatch(1);
        try {
            Callable<byte[]> load = () -> { start.await(); return store.load(FIRST); };
            Future<byte[]> a = workers.submit(load), b = workers.submit(load); start.countDown();
            assertArrayEquals(IMAGE, a.get(3, TimeUnit.SECONDS)); assertArrayEquals(IMAGE, b.get(3, TimeUnit.SECONDS));
            assertEquals(1, downloads.get());
        } finally { workers.shutdownNow(); }
    }

    @Test public void failedResponsesAreNotCachedAndTheNextBindCanRetry() throws Exception {
        File directory = temporary.newFolder(); AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore store = new RecipeImageStore(directory, 1024, url -> {
            Response response = new Response(url); if (downloads.incrementAndGet() == 1) response.status = 404; return response;
        });
        IOException failure = assertThrows(IOException.class, () -> store.load(FIRST));
        assertTrue(failure.getMessage().contains("404")); assertEquals(0, directory.listFiles().length);
        assertArrayEquals(IMAGE, store.load(FIRST)); assertEquals(2, downloads.get());
    }

    @Test public void invalidContentAndOversizedResponsesAreRejectedAndDisconnected() throws Exception {
        File directory = temporary.newFolder(); Response[] last = new Response[1];
        RecipeImageStore html = new RecipeImageStore(directory, 1024, url -> { last[0] = new Response(url); last[0].type = "text/html"; return last[0]; });
        assertThrows(IOException.class, () -> html.load(FIRST)); assertTrue(last[0].disconnected);
        RecipeImageStore oversized = new RecipeImageStore(directory, 1024, url -> { last[0] = new Response(url); last[0].length = 9L * 1024 * 1024; return last[0]; });
        assertThrows(IOException.class, () -> oversized.load(FIRST)); assertTrue(last[0].disconnected);
        assertEquals(0, directory.listFiles().length);
    }

    @Test public void unrelatedUrlsAndRedirectsNeverReachAnotherHost() throws Exception {
        AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore store = new RecipeImageStore(temporary.newFolder(), 1024, url -> {
            downloads.incrementAndGet(); Response response = new Response(url); response.status = 302;
            response.location = "https://other.example/image.webp"; return response;
        });
        assertThrows(IOException.class, () -> store.load("https://other.example/image.webp")); assertEquals(0, downloads.get());
        assertThrows(IOException.class, () -> store.load(FIRST)); assertEquals(1, downloads.get());
    }

    @Test public void cacheWriteFailureDoesNotHideTheDownloadedImage() throws Exception {
        File notADirectory = temporary.newFile();
        RecipeImageStore store = new RecipeImageStore(notADirectory, 1024, Response::new);
        assertArrayEquals(IMAGE, store.load(FIRST));
    }

    @Test public void invalidDecodedImagesCanBeDiscardedAndFetchedAgain() throws Exception {
        AtomicInteger downloads = new AtomicInteger();
        RecipeImageStore store = new RecipeImageStore(temporary.newFolder(), 1024, url -> { downloads.incrementAndGet(); return new Response(url); });
        store.load(FIRST); store.discard(FIRST); store.load(FIRST); assertEquals(2, downloads.get());
    }
}
