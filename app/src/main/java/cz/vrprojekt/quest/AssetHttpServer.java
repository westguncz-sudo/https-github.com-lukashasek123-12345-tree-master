package cz.vrprojekt.quest;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Malicky HTTP server, ktery servíruje soubory ze slozky assets/web.
 * Posloucha jen na 127.0.0.1, takze je dostupny pouze z tohoto zarizeni.
 * Diky adrese http://127.0.0.1 bere prohlizec stranku jako "secure context",
 * takze funguje WebXR (VR rezim a ovladani rukama).
 */
final class AssetHttpServer {

    private static final String TAG = "AssetHttpServer";
    private static final String ROOT = "web";
    /** Porty, ktere zkusime po rade obsadit. */
    private static final int[] PORTS = {8787, 8788, 8789, 8790, 8791};

    private final AssetManager assets;
    private ServerSocket socket;
    private ExecutorService workers;
    private Thread acceptThread;
    private volatile boolean running;
    private int port = -1;

    AssetHttpServer(AssetManager assets) {
        this.assets = assets;
    }

    /** Spusti server. Vraci port, na kterem bezi. */
    int start() throws IOException {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        IOException last = null;
        for (int candidate : PORTS) {
            try {
                socket = new ServerSocket(candidate, 16, loopback);
                port = candidate;
                last = null;
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (socket == null) {
            throw last != null ? last : new IOException("Nepodarilo se obsadit zadny port.");
        }

        running = true;
        workers = Executors.newFixedThreadPool(4);
        acceptThread = new Thread(this::acceptLoop, "asset-http-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        Log.i(TAG, "Server bezi na http://127.0.0.1:" + port + "/");
        return port;
    }

    int getPort() {
        return port;
    }

    String getBaseUrl() {
        return "http://127.0.0.1:" + port + "/";
    }

    void stop() {
        running = false;
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) {
        }
        if (workers != null) workers.shutdownNow();
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket client = socket.accept();
                workers.execute(() -> handle(client));
            } catch (IOException e) {
                if (running) Log.w(TAG, "accept selhal", e);
            }
        }
    }

    private void handle(Socket client) {
        try (Socket c = client) {
            c.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(c.getInputStream());
            OutputStream out = c.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            // Zbytek hlavicek prectem a zahodime.
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) { /* ignorujeme */ }

            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                sendError(out, 400, "Bad Request");
                return;
            }
            String method = parts[0].toUpperCase(Locale.ROOT);
            if (!method.equals("GET") && !method.equals("HEAD")) {
                sendError(out, 405, "Method Not Allowed");
                return;
            }

            String path = parts[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);
            int h = path.indexOf('#');
            if (h >= 0) path = path.substring(0, h);
            path = java.net.URLDecoder.decode(path, "UTF-8");
            if (path.isEmpty() || path.equals("/")) path = "/index.html";

            String assetPath = normalize(path);
            if (assetPath == null) {
                sendError(out, 403, "Forbidden");
                return;
            }

            serveAsset(out, ROOT + "/" + assetPath, method.equals("HEAD"));
        } catch (IOException e) {
            Log.w(TAG, "Chyba pri obsluze pozadavku", e);
        }
    }

    /** Odstrani ".." a uvodni lomitka. Vraci null, pokud je cesta podezrela. */
    private static String normalize(String path) {
        while (path.startsWith("/")) path = path.substring(1);
        if (path.isEmpty()) return null;
        for (String seg : path.split("/")) {
            if (seg.equals("..")) return null;
        }
        return path;
    }

    private void serveAsset(OutputStream out, String assetPath, boolean headOnly) throws IOException {
        // Nejdriv zkusime nekomprimovany asset - da se streamovat a zname delku.
        try (AssetFileDescriptor afd = assets.openFd(assetPath)) {
            long length = afd.getLength();
            writeHeader(out, 200, "OK", mimeOf(assetPath), length);
            if (!headOnly) {
                try (FileInputStream fis = afd.createInputStream()) {
                    copy(fis, out, length);
                }
            }
            out.flush();
            return;
        } catch (IOException notDirect) {
            // Asset je v APK zkomprimovany - nactem ho do pameti.
        }

        byte[] data;
        try (InputStream is = assets.open(assetPath)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            int read;
            while ((read = is.read(chunk)) != -1) buffer.write(chunk, 0, read);
            data = buffer.toByteArray();
        } catch (IOException missing) {
            sendError(out, 404, "Not Found");
            return;
        }
        writeHeader(out, 200, "OK", mimeOf(assetPath), data.length);
        if (!headOnly) out.write(data);
        out.flush();
    }

    private static void copy(InputStream in, OutputStream out, long length) throws IOException {
        byte[] chunk = new byte[32768];
        long remaining = length;
        while (remaining > 0) {
            int want = (int) Math.min(chunk.length, remaining);
            int read = in.read(chunk, 0, want);
            if (read == -1) break;
            out.write(chunk, 0, read);
            remaining -= read;
        }
    }

    private static void writeHeader(OutputStream out, int code, String reason,
                                    String mime, long length) throws IOException {
        String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + mime + "\r\n"
                + "Content-Length: " + length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n"
                + "\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
    }

    private static void sendError(OutputStream out, int code, String reason) throws IOException {
        byte[] body = ("<h1>" + code + " " + reason + "</h1>").getBytes(StandardCharsets.UTF_8);
        writeHeader(out, code, reason, "text/html; charset=utf-8", body.length);
        out.write(body);
        out.flush();
    }

    private static String mimeOf(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html; charset=utf-8";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "application/javascript; charset=utf-8";
        if (p.endsWith(".css")) return "text/css; charset=utf-8";
        if (p.endsWith(".json")) return "application/json; charset=utf-8";
        if (p.endsWith(".glb")) return "model/gltf-binary";
        if (p.endsWith(".gltf")) return "model/gltf+json";
        if (p.endsWith(".bin")) return "application/octet-stream";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".mp3")) return "audio/mpeg";
        if (p.endsWith(".ogg")) return "audio/ogg";
        if (p.endsWith(".wav")) return "audio/wav";
        if (p.endsWith(".mp4")) return "video/mp4";
        if (p.endsWith(".hdr")) return "application/octet-stream";
        return "application/octet-stream";
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') buffer.write(b);
        }
        if (b == -1 && buffer.size() == 0) return null;
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
