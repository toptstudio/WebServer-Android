package studio.topt.webserver;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;

public class Server extends Thread {
    private final CopyOnWriteArrayList<Socket> clientList = new CopyOnWriteArrayList<>();
    private ServerSocket listener;
    private volatile boolean running = true;

    // Four active requests and a bounded FIFO backlog for short bursts of concurrent clients.
    private final ThreadPoolExecutor requestWorkers = new ThreadPoolExecutor(
            4, 4, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<Runnable>(32),
            new ThreadPoolExecutor.AbortPolicy()
    );

    public Server(String ip, int port, boolean useHttps) throws Exception {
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
        while (running) {
            try {
                Socket socket = listener.accept();
                if (GlobalVars.highSpeedMode) {
                    socket.setSendBufferSize(262144);
                    socket.setReceiveBufferSize(262144);
                    socket.setTcpNoDelay(true);
                }
                try {
                    ServerHandler handler = new ServerHandler(socket, this);
                    clientList.add(socket);
                    requestWorkers.execute(handler);
                } catch (RejectedExecutionException full) {
                    clientList.remove(socket);
                    sendRetryableBusy(socket);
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
                AppLogger.log("WebServer", "Accept failed (non-close)", e);
                try { Thread.sleep(100); } catch (InterruptedException ie) { break; }
            }
        }
    }

    public void stopServer() {
        running = false;
        requestWorkers.shutdownNow();
        if (listener != null && !listener.isClosed()) {
            try { listener.close(); } catch (IOException ignored) {}
        }
        for (Socket s : clientList) {
            try { s.close(); } catch (IOException ignored) {}
        }
        clientList.clear();
    }

    private void sendRetryableBusy(Socket socket) {
        try {
            byte[] body = "Server busy. Please retry.\n".getBytes(StandardCharsets.UTF_8);
            String response = "HTTP/1.1 503 Service Unavailable\r\n" +
                    "Content-Type: text/plain; charset=utf-8\r\n" +
                    "Content-Length: " + body.length + "\r\n" +
                    "Retry-After: 2\r\n" +
                    "Connection: close\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(response.getBytes(StandardCharsets.UTF_8));
            out.write(body);
            out.flush();
        } catch (IOException ignored) {
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    public void removeClient(Socket socket) {
        clientList.remove(socket);
    }
}