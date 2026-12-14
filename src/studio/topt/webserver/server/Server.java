package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.util.AppLogger;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;

public class Server extends Thread {
    private static final int REQUEST_WORKERS = 12;
    private static final int PENDING_REQUESTS = 24;

    private final CopyOnWriteArrayList<Socket> clientList = new CopyOnWriteArrayList<>();
    private final ThreadPoolExecutor requestWorkers;
    private ServerSocket listener;
    private volatile boolean running = true;

    public Server(String ip, int port, boolean useHttps) throws Exception {
        final AtomicInteger workerNumber = new AtomicInteger(1);
        requestWorkers = new ThreadPoolExecutor(
                REQUEST_WORKERS,
                REQUEST_WORKERS,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<Runnable>(PENDING_REQUESTS),
                new ThreadFactory() {
                    @Override public Thread newThread(Runnable task) {
                        Thread thread = new Thread(task, "WebServer-Request-" + workerNumber.getAndIncrement());
                        thread.setDaemon(true);
                        return thread;
                    }
                },
                new ThreadPoolExecutor.AbortPolicy());

        if (useHttps) {
            SSLServerSocketFactory factory = KeystoreProvider.getSSLServerSocketFactory(GlobalVars.appContext);
            SSLServerSocket sslSocket = (SSLServerSocket) factory.createServerSocket();
            sslSocket.setReuseAddress(true);
            sslSocket.bind(new InetSocketAddress(InetAddress.getByName(ip), port), 50);
            configureSSL(sslSocket);
            listener = sslSocket;
        } else {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByName(ip), port), 50);
            listener = ss;
        }
    }

    private void configureSSL(SSLServerSocket sslSocket) {
        List<String> protocols = new ArrayList<>();
        for (String p : sslSocket.getSupportedProtocols()) {
            if (p.equals("SSLv3") || p.equals("SSLv2Hello")) continue;
            protocols.add(p);
        }
        sslSocket.setEnabledProtocols(protocols.toArray(new String[0]));

        List<String> allCiphers = new ArrayList<>();
        for (String c : sslSocket.getSupportedCipherSuites()) {
            allCiphers.add(c);
        }
        List<String> filtered = new ArrayList<>();
        for (String c : allCiphers) {
            if (c.contains("_WITH_NULL_") || c.contains("_anon_") ||
                c.contains("_EXPORT_") || c.contains("_DES_")) continue;
            filtered.add(c);
        }
        if (filtered.isEmpty()) {
            for (String c : allCiphers) {
                if (c.contains("_WITH_AES_") && c.contains("_GCM_")) {
                    filtered.add(c);
                    break;
                }
            }
            if (filtered.isEmpty()) filtered.add(allCiphers.get(0));
        }
        sslSocket.setEnabledCipherSuites(filtered.toArray(new String[0]));
    }

    @Override
    public void run() {
        int consecutiveFailures = 0;
        while (running) {
            try {
                Socket socket = listener.accept();
                consecutiveFailures = 0;
                if (GlobalVars.highSpeedMode) {
                    socket.setSendBufferSize(262144);
                    socket.setReceiveBufferSize(262144);
                    socket.setTcpNoDelay(true);
                }
                try {
                    ServerHandler handler = new ServerHandler(socket, this);
                    clientList.add(socket);
                    try {
                        // Twelve requests run at once; up to twenty-four accepted requests wait
                        // in FIFO order. This keeps simultaneous chunk uploads from
                        // creating an unbounded number of memory-heavy handler threads.
                        requestWorkers.execute(handler);
                    } catch (RejectedExecutionException full) {
                        clientList.remove(socket);
                        sendBusyResponse(socket);
                        AppLogger.log("WebServer", "Request queue full; returned HTTP 503 with Retry-After");
                    }
                } catch (Throwable t) {
                    clientList.remove(socket);
                    try { socket.close(); } catch (IOException ignored) {}
                    AppLogger.log("WebServer", "Failed to create handler", t);
                }
            } catch (IOException e) {
                if (!running) break;
                if (listener.isClosed()) {
                    running = false;
                    AppLogger.log("WebServer", "Server socket closed – stopping");
                    break;
                }
                consecutiveFailures++;
                AppLogger.log("WebServer", "Accept failed (non-close, " + consecutiveFailures + " in a row)", e);
                if (consecutiveFailures >= 10) {
                    // A repeated run of failures on the exact same listening socket, with
                    // isClosed() never actually reporting it closed, points to the socket
                    // itself being invalid rather than a string of independently transient
                    // per-connection errors - typically its network interface disappeared
                    // out from under it. Stop rather than spin on a dead socket forever.
                    running = false;
                    AppLogger.log("WebServer", "Too many consecutive accept failures - stopping so the server can be restarted");
                    break;
                }
                try { Thread.sleep(100); } catch (InterruptedException ie) { break; }
            }
        }
    }

    private void sendBusyResponse(Socket socket) {
        try {
            byte[] body = "{\"status\":\"busy\",\"message\":\"Server queue is full. Retry this request; unfinished chunk uploads remain resumable.\"}"
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            String headers = "HTTP/1.1 503 Service Unavailable\r\n"
                    + "Content-Type: application/json; charset=UTF-8\r\n"
                    + "Retry-After: 3\r\n"
                    + "Cache-Control: no-store\r\n"
                    + "Connection: close\r\n"
                    + "Content-Length: " + body.length + "\r\n\r\n";
            java.io.OutputStream out = socket.getOutputStream();
            out.write(headers.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    public void stopServer() {
        running = false;
        if (listener != null && !listener.isClosed()) {
            try { listener.close(); } catch (IOException ignored) {}
        }
        requestWorkers.shutdownNow();
        for (Socket s : clientList) {
            try { s.close(); } catch (IOException ignored) {}
        }
        clientList.clear();
    }

    public void removeClient(Socket socket) {
        clientList.remove(socket);
    }
}