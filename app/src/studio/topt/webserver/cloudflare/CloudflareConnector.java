package studio.topt.webserver.cloudflare;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.json.JSONException;
import org.json.JSONObject;

public final class CloudflareConnector implements Closeable {
  public interface Listener {
    void onState(String state);

    void onError(String message);
  }

  private static final String WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
  private static final int OP_CONTINUATION = 0x0;
  private static final int OP_TEXT = 0x1;
  private static final int OP_BINARY = 0x2;
  private static final int OP_CLOSE = 0x8;
  private static final int OP_PING = 0x9;
  private static final int OP_PONG = 0xA;
  private static final int BIN_REQUEST_BODY = 0x01;
  private static final int BIN_RESPONSE_BODY = 0x02;
  private static final int MAX_WS_FRAME = 1024 * 1024;
  private static final int BODY_BUFFER = 48 * 1024;
  private static final int CONNECT_TIMEOUT_MS = 20_000;
  private static final int READ_TIMEOUT_MS = 45_000;
  private static final int RESPONSE_IDLE_TIMEOUT_MS = 180_000;
  private static final long MAX_SPOOLED_REQUEST_BYTES = 1024L * 1024L * 1024L;
  private final Listener listener;
  private final File spoolDirectory;
  private final AtomicBoolean running = new AtomicBoolean(false);
  private final AtomicBoolean reconnectRequested = new AtomicBoolean(false);
  private final Map<String, RequestTask> requests = new ConcurrentHashMap<>();
  private final SecureRandom random = new SecureRandom();
  private volatile String relayHost;
  private volatile String connectorSecret;
  private volatile int localPort;
  private volatile SSLSocket socket;
  private volatile DataInputStream input;
  private volatile DataOutputStream output;
  private volatile Thread connectionThread;

  public CloudflareConnector(Listener listener, File spoolDirectory) {
    this.listener = listener;
    this.spoolDirectory = spoolDirectory;
  }

  public synchronized void start(String relayHost, String connectorSecret, int localPort) {
    if (running.get()) return;
    if (relayHost == null || relayHost.trim().isEmpty())
      throw new IllegalArgumentException("Relay hostname is required");
    if (connectorSecret == null || connectorSecret.length() < 24)
      throw new IllegalArgumentException("Connector secret must contain at least 24 characters");
    if (localPort < 1 || localPort > 65535)
      throw new IllegalArgumentException("Invalid local HTTP port");
    String host =
        relayHost
            .trim()
            .replaceFirst("(?i)^wss://", "")
            .replaceFirst("(?i)^https://", "")
            .replaceAll("/+$", "");
    if (host.contains("/") || host.contains("@") || host.contains(":") || host.contains("\\"))
      throw new IllegalArgumentException("Enter a hostname only, without scheme, path or port");
    this.relayHost = host;
    this.connectorSecret = connectorSecret;
    this.localPort = localPort;
    running.set(true);
    connectionThread = new Thread(this::connectionLoop, "CloudflareAndroidConnector");
    connectionThread.setDaemon(true);
    connectionThread.start();
  }

  public synchronized void stop() {
    running.set(false);
    reconnectRequested.set(false);
    closeQuietly(socket);
    for (RequestTask task : requests.values()) task.cancel("Hosting stopped");
    requests.clear();
    notifyState("stopped");
  }

  @Override
  public void close() {
    stop();
  }

  public boolean isRunning() {
    return running.get();
  }

  public void reconnectNow() {
    if (!running.get()) return;
    reconnectRequested.set(true);
    closeCurrentSocket();
    Thread thread = connectionThread;
    if (thread != null) thread.interrupt();
  }

  private void connectionLoop() {
    long delayMs = 3_000;
    while (running.get()) {
      try {
        notifyState("connecting");
        connectOnce();
        if (running.get()) notifyState("connected");
        delayMs = 3_000;
        readFrames();
        if (running.get()) throw new IOException("Cloudflare relay disconnected");
      } catch (Exception e) {
        closeCurrentSocket();
        for (RequestTask task : requests.values()) task.cancel("Cloudflare connector disconnected");
        requests.clear();
        if (running.get()) {
          notifyError(safeMessage(e));
          notifyState("reconnecting");
          boolean manualReconnect = reconnectRequested.getAndSet(false);
          if (manualReconnect) {
            delayMs = 3_000;
          } else {
            try {
              Thread.sleep(delayMs);
            } catch (InterruptedException interrupted) {
              if (!running.get()) break;
            }
            delayMs = Math.min(delayMs * 2, 60_000);
          }
        }
      }
    }
    closeCurrentSocket();
  }

  private void connectOnce() throws Exception {
    Socket transport = new Socket();
    SSLSocket ssl = null;
    try {
      transport.connect(new InetSocketAddress(relayHost, 443), CONNECT_TIMEOUT_MS);
      SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
      ssl = (SSLSocket) factory.createSocket(transport, relayHost, 443, true);
    } catch (Exception e) {
      closeQuietly(transport);
      throw e;
    }
    List<String> secureProtocols = new ArrayList<>();
    for (String protocol : ssl.getSupportedProtocols()) {
      if ("TLSv1.3".equals(protocol) || "TLSv1.2".equals(protocol)) {
        secureProtocols.add(protocol);
      }
    }
    if (secureProtocols.isEmpty()) {
      closeQuietly(ssl);
      throw new IOException("This Android device does not support TLS 1.2 or newer");
    }
    ssl.setEnabledProtocols(secureProtocols.toArray(new String[0]));
    this.socket = ssl;
    SSLParameters parameters = ssl.getSSLParameters();
    parameters.setEndpointIdentificationAlgorithm("HTTPS");
    ssl.setSSLParameters(parameters);
    ssl.setSoTimeout(READ_TIMEOUT_MS);
    ssl.startHandshake();
    BufferedInputStream rawIn = new BufferedInputStream(ssl.getInputStream());
    DataOutputStream rawOut = new DataOutputStream(new BufferedOutputStream(ssl.getOutputStream()));
    byte[] nonce = new byte[16];
    random.nextBytes(nonce);
    String key = android.util.Base64.encodeToString(nonce, android.util.Base64.NO_WRAP);
    String request =
        "GET /__connector HTTP/1.1\r\n"
            + "Host: "
            + relayHost
            + "\r\n"
            + "Upgrade: websocket\r\n"
            + "Connection: Upgrade\r\n"
            + "Sec-WebSocket-Key: "
            + key
            + "\r\n"
            + "Sec-WebSocket-Version: 13\r\n"
            + "Authorization: Bearer "
            + connectorSecret
            + "\r\n"
            + "User-Agent: WebServer-Android-Cloudflare/1\r\n\r\n";
    rawOut.write(request.getBytes(StandardCharsets.ISO_8859_1));
    rawOut.flush();
    String status = readAsciiLine(rawIn, 8192);
    if (status == null || !status.matches("HTTP/1\\.[01] 101(?: .*|$)")) {
      String detail = status == null ? "No response" : status;
      throw new IOException("Cloudflare WebSocket handshake rejected: " + detail);
    }
    Map<String, String> responseHeaders = new HashMap<>();
    String line;
    int headerBytes = status.length();
    while ((line = readAsciiLine(rawIn, 8192)) != null && !line.isEmpty()) {
      headerBytes += line.length();
      if (headerBytes > 32 * 1024)
        throw new IOException("WebSocket handshake headers are too large");
      int split = line.indexOf(':');
      if (split > 0)
        responseHeaders.put(
            line.substring(0, split).trim().toLowerCase(), line.substring(split + 1).trim());
    } // RFC 6455 §4.2.2 mandates SHA-1 for Sec-WebSocket-Accept; this is not a general-purpose
    // digest.
    String expected =
        android.util.Base64.encodeToString(
            // codeql[java/potentially-weak-cryptographic-algorithm]
            MessageDigest.getInstance("SHA-1")
                .digest((key + WS_GUID).getBytes(StandardCharsets.US_ASCII)),
            android.util.Base64.NO_WRAP);
    String actual = responseHeaders.get("sec-websocket-accept");
    if (!expected.equals(actual))
      throw new IOException("Cloudflare WebSocket accept key did not match");
    this.socket = ssl;
    this.input = new DataInputStream(rawIn);
    this.output = rawOut;
    sendText(json("type", "hello_ack", "protocol", 1));
  }

  private void readFrames() throws IOException {
    ByteArrayOutputStream fragments = null;
    int fragmentOpcode = -1;
    while (running.get()) {
      int first;
      try {
        first = input.readUnsignedByte();
      } catch (SocketTimeoutException timeout) {
        sendFrame(OP_PING, new byte[0]);
        continue;
      }
      int second = input.readUnsignedByte();
      boolean fin = (first & 0x80) != 0;
      int opcode = first & 0x0f;
      boolean masked = (second & 0x80) != 0;
      long length = second & 0x7f;
      if (length == 126) length = input.readUnsignedShort();
      else if (length == 127) {
        length = input.readLong();
        if (length < 0) throw new IOException("Invalid WebSocket frame length");
      }
      if (length > MAX_WS_FRAME)
        throw new IOException("Cloudflare frame exceeds local safety limit");
      byte[] mask = null;
      if (masked) {
        mask = new byte[4];
        input.readFully(mask);
      }
      byte[] payload = new byte[(int) length];
      input.readFully(payload);
      if (masked) for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i & 3];
      if (opcode == OP_PING) {
        sendFrame(OP_PONG, payload);
        continue;
      }
      if (opcode == OP_PONG) continue;
      if (opcode == OP_CLOSE) {
        sendFrame(OP_CLOSE, payload);
        throw new IOException("Cloudflare closed the connector WebSocket");
      }
      if (opcode == OP_CONTINUATION) {
        ByteArrayOutputStream currentFragments = fragments;
        if (currentFragments == null)
          throw new IOException("Unexpected WebSocket continuation frame");
        byte[] completedPayload = appendFragmentLocked(currentFragments, payload, fin);
        if (fin) {
          int completedOpcode = fragmentOpcode;
          if (fragments == currentFragments) fragments = null;
          fragmentOpcode = -1;
          dispatchMessage(completedOpcode, completedPayload);
        }
        continue;
      }
      if (opcode != OP_TEXT && opcode != OP_BINARY)
        throw new IOException("Unsupported WebSocket opcode " + opcode);
      if (!fin) {
        fragments = new ByteArrayOutputStream();
        fragments.write(payload);
        fragmentOpcode = opcode;
        continue;
      }
      dispatchMessage(opcode, payload);
    }
  }

  private static byte[] appendFragmentLocked(
      ByteArrayOutputStream fragments, byte[] payload, boolean complete) throws IOException {
    synchronized (fragments) {
      int currentSize = fragments.size();
      if (payload.length > MAX_WS_FRAME - currentSize)
        throw new IOException("Fragmented WebSocket message is too large");
      fragments.write(payload, 0, payload.length);
      return complete ? fragments.toByteArray() : null;
    }
  }

  private void dispatchMessage(int opcode, byte[] payload) throws IOException {
    if (opcode == OP_TEXT) {
      try {
        handleControl(new JSONObject(new String(payload, StandardCharsets.UTF_8)));
      } catch (JSONException e) {
        throw new IOException("Invalid relay control message", e);
      }
    } else if (opcode == OP_BINARY) {
      handleBinary(payload);
    }
  }

  private void handleControl(JSONObject message) throws IOException {
    String type = message.optString("type", "");
    String id = message.optString("id", "");
    if ("hello".equals(type)) {
      sendText(json("type", "hello_ack", "protocol", 1));
    } else if ("req_start".equals(type)) {
      RequestTask task = new RequestTask(id, message);
      RequestTask old = requests.put(id, task);
      if (old != null) old.cancel("Duplicate request identifier");
      try {
        task.open();
      } catch (Exception e) {
        requests.remove(id);
        sendControl(json("type", "res_error", "id", id, "message", safeMessage(e)));
      }
    } else if ("req_body_seq".equals(type)) {
      RequestTask task = requests.get(id);
      int sequence = message.optInt("sequence", -1);
      if (task == null) {
        sendControl(
            json(
                "type",
                "req_body_error",
                "id",
                id,
                "sequence",
                sequence,
                "message",
                "Origin request is no longer active"));
      } else if (task.bodyWriteFailed) {
        sendControl(
            json(
                "type",
                "req_body_error",
                "id",
                id,
                "sequence",
                sequence,
                "message",
                task.bodyWriteFailure == null
                    ? "Origin rejected request body"
                    : task.bodyWriteFailure));
        requests.remove(id, task);
        task.cancel("Request body forwarding failed");
      } else {
        sendControl(json("type", "req_body_ack", "id", id, "sequence", sequence));
      }
    } else if ("req_end".equals(type)) {
      RequestTask task = requests.get(id);
      if (task != null) task.finishRequestBodyAndReadResponse();
    } else if ("window".equals(type)) {
      RequestTask task = requests.get(id);
      if (task != null) task.addCredit(Math.max(0, message.optInt("bytes", 0)));
    } else if ("abort".equals(type)) {
      RequestTask task = requests.remove(id);
      if (task != null) task.cancel(message.optString("reason", "Request cancelled"));
    } else if ("health_check".equals(type)) {
      boolean ready = false;
      try (Socket probe = new Socket()) {
        probe.connect(new InetSocketAddress("127.0.0.1", localPort), 900);
        ready = true;
      } catch (Exception ignored) {
      }
      sendControl(
          json(
              "type",
              "health_result",
              "probeId",
              message.optString("probeId", ""),
              "ready",
              ready));
    } else if ("origin_pong".equals(type)) {
    }
  }

  private void handleBinary(byte[] frame) throws IOException {
    if (frame.length < 3) return;
    int idLength = ((frame[1] & 0xff) << 8) | (frame[2] & 0xff);
    if (idLength < 1 || frame.length < 3 + idLength) return;
    int opcode = frame[0] & 0xff;
    String id = new String(frame, 3, idLength, StandardCharsets.UTF_8);
    RequestTask task = requests.get(id);
    if (task == null) return;
    if (opcode == BIN_REQUEST_BODY) {
      try {
        task.writeRequestBody(frame, 3 + idLength, frame.length - (3 + idLength));
      } catch (IOException e) {
        task.failBodyWrite(safeMessage(e));
      }
    }
  }

  private final class RequestTask {
    final String id;
    final String method;
    final String path;
    final JSONObject requestHeaders;
    final long contentLength;
    final boolean hasBody;
    final String visitorHost;
    final String visitorScheme;
    final String visitorIp;
    final Object creditLock = new Object();
    volatile Socket connection;
    volatile BufferedInputStream connectionInput;
    volatile BufferedOutputStream connectionOutput;
    volatile java.io.OutputStream requestOutput;
    volatile File bodySpool;
    volatile FileOutputStream bodySpoolOutput;
    volatile long spooledBytes;
    volatile long receivedBytes;
    volatile boolean cancelled;
    volatile boolean requestEnded;
    volatile boolean bodyWriteFailed;
    volatile String bodyWriteFailure;
    long responseCredit;

    RequestTask(String id, JSONObject info) {
      this.id = id;
      this.method = info.optString("method", "GET");
      this.path = info.optString("path", "/");
      this.requestHeaders =
          info.optJSONObject("headers") == null ? new JSONObject() : info.optJSONObject("headers");
      this.contentLength = info.isNull("contentLength") ? -1 : info.optLong("contentLength", -1);
      this.hasBody = info.optBoolean("hasBody", false);
      this.visitorHost = info.optString("visitorHost", "");
      this.visitorScheme = info.optString("visitorScheme", "https");
      this.visitorIp = info.optString("visitorIp", "");
    }

    void open() throws Exception {
      if (!method.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]{1,32}"))
        throw new IOException("Invalid HTTP request method");
      if (!path.startsWith("/")
          || path.startsWith("//")
          || path.contains("\r")
          || path.contains("\n")
          || path.contains("\\")) {
        throw new IOException("Invalid origin request path");
      }
      Socket local = new Socket();
      local.connect(new InetSocketAddress("127.0.0.1", localPort), CONNECT_TIMEOUT_MS);
      local.setSoTimeout(READ_TIMEOUT_MS);
      local.setTcpNoDelay(true);
      connection = local;
      connectionInput = new BufferedInputStream(local.getInputStream(), BODY_BUFFER);
      connectionOutput = new BufferedOutputStream(local.getOutputStream(), BODY_BUFFER);
      if (hasBody && contentLength < 0) {
        if (spoolDirectory == null || (!spoolDirectory.exists() && !spoolDirectory.mkdirs())) {
          throw new IOException("Private cache directory is unavailable for a streaming request");
        }
        bodySpool = File.createTempFile("cloudflare-request-", ".body", spoolDirectory);
        bodySpoolOutput = new FileOutputStream(bodySpool);
      } else {
        writeRequestHeaders(hasBody ? contentLength : -1);
        if (hasBody) requestOutput = connectionOutput;
      }
    }

    private void writeRequestHeaders(long outgoingLength) throws IOException {
      BufferedOutputStream out = connectionOutput;
      if (out == null) throw new IOException("Local origin socket is unavailable");
      String host = visitorHost == null || visitorHost.isEmpty() ? "127.0.0.1" : visitorHost;
      if (host.contains("\r") || host.contains("\n")) host = "127.0.0.1";
      StringBuilder headers = new StringBuilder();
      headers.append(method).append(' ').append(path).append(" HTTP/1.1\r\n");
      headers.append("Host: ").append(host).append("\r\n");
      java.util.Iterator<String> keys = requestHeaders.keys();
      while (keys.hasNext()) {
        String key = keys.next();
        String lower = key.toLowerCase(java.util.Locale.US);
        if (isHopByHop(lower)
            || "host".equals(lower)
            || "content-length".equals(lower)
            || "transfer-encoding".equals(lower)
            || "expect".equals(lower)
            || "forwarded".equals(lower)
            || "x-forwarded-for".equals(lower)
            || "x-forwarded-host".equals(lower)
            || "x-forwarded-proto".equals(lower)
            || "true-client-ip".equals(lower)
            || "x-real-ip".equals(lower)
            || "x-client-ip".equals(lower)
            || "x-cluster-client-ip".equals(lower)
            || "x-original-forwarded-for".equals(lower)) continue;
        if (!key.matches("[!#$%&'*+.^_`|~0-9A-Za-z-]{1,128}")) continue;
        String value = requestHeaders.optString(key, "");
        if (!value.contains("\r") && !value.contains("\n"))
          headers.append(key).append(": ").append(value).append("\r\n");
      }
      if (outgoingLength >= 0)
        headers.append("Content-Length: ").append(outgoingLength).append("\r\n");
      headers
          .append("X-Forwarded-Proto: ")
          .append("https".equalsIgnoreCase(visitorScheme) ? "https" : "http")
          .append("\r\n");
      if (visitorIp != null
          && !visitorIp.isEmpty()
          && !visitorIp.contains("\r")
          && !visitorIp.contains("\n")) {
        headers.append("X-Forwarded-For: ").append(visitorIp).append("\r\n");
      }
      headers.append("Connection: close\r\n\r\n");
      out.write(headers.toString().getBytes(StandardCharsets.ISO_8859_1));
      out.flush();
    }

    void writeRequestBody(byte[] bytes, int offset, int length) throws IOException {
      if (cancelled) return;
      if (requestOutput != null) {
        if (contentLength >= 0 && receivedBytes + length > contentLength)
          throw new IOException("Request body exceeded its declared Content-Length");
        requestOutput.write(bytes, offset, length);
        requestOutput.flush();
        receivedBytes += length;
      } else if (bodySpoolOutput != null) {
        if (spooledBytes + length > MAX_SPOOLED_REQUEST_BYTES)
          throw new IOException("Unknown-length request body exceeds the 1 GiB safety limit");
        long usable = spoolDirectory.getUsableSpace();
        if (usable > 0 && usable < length + (1024L * 1024L))
          throw new IOException("Not enough private storage to spool the incoming request");
        bodySpoolOutput.write(bytes, offset, length);
        bodySpoolOutput.flush();
        spooledBytes += length;
      } else if (length > 0) {
        throw new IOException("Unexpected request body data for a bodyless request");
      }
    }

    void failBodyWrite(String message) {
      bodyWriteFailed = true;
      bodyWriteFailure = message;
      cleanupSpool();
      Socket current = connection;
      if (current != null)
        try {
          current.close();
        } catch (Exception ignored) {
        }
    }

    void finishRequestBodyAndReadResponse() {
      if (requestEnded || cancelled) return;
      requestEnded = true;
      try {
        if (bodyWriteFailed)
          throw new IOException(
              bodyWriteFailure == null ? "Request body forwarding failed" : bodyWriteFailure);
        if (bodySpoolOutput != null) {
          bodySpoolOutput.flush();
          bodySpoolOutput.close();
          bodySpoolOutput = null;
          writeRequestHeaders(spooledBytes);
          requestOutput = connectionOutput;
          try (FileInputStream bodyInput = new FileInputStream(bodySpool)) {
            byte[] copyBuffer = new byte[BODY_BUFFER];
            int count;
            while ((count = bodyInput.read(copyBuffer)) != -1) {
              if (cancelled) throw new IOException("Request was cancelled");
              requestOutput.write(copyBuffer, 0, count);
            }
            requestOutput.flush();
          }
          requestOutput = null;
        }
        if (contentLength >= 0 && hasBody && receivedBytes != contentLength) {
          throw new IOException("Request body ended before its declared Content-Length");
        }
        if (requestOutput != null) {
          requestOutput.flush();
          requestOutput = null;
        }
        Thread responseThread = new Thread(this::streamResponse, "CloudflareOriginResponse-" + id);
        responseThread.setDaemon(true);
        responseThread.start();
      } catch (IOException e) {
        cleanupSpool();
        sendError(safeMessage(e));
        cancel("Request body could not be forwarded");
      }
    }

    void streamResponse() {
      try {
        BufferedInputStream in = connectionInput;
        if (in == null || cancelled) return;
        ResponseHead head = readResponseHead(in);
        while (head.status >= 100 && head.status < 200 && head.status != 101)
          head = readResponseHead(in);
        JSONObject headers = new JSONObject();
        java.util.Set<String> connectionTokens = new java.util.HashSet<>();
        String connectionHeader = head.headers.get("connection");
        if (connectionHeader != null) {
          for (String token : connectionHeader.split(",")) {
            if (!token.trim().isEmpty())
              connectionTokens.add(token.trim().toLowerCase(java.util.Locale.US));
          }
        }
        for (Map.Entry<String, String> entry : head.headers.entrySet()) {
          String lower = entry.getKey().toLowerCase(java.util.Locale.US);
          if (!isHopByHop(lower) && !connectionTokens.contains(lower))
            headers.put(entry.getKey(), entry.getValue());
        }
        if (!head.setCookies.isEmpty()) {
          org.json.JSONArray cookies = new org.json.JSONArray();
          for (String cookie : head.setCookies) cookies.put(cookie);
          headers.put("Set-Cookie", cookies);
        }
        headers.put("X-Content-Type-Options", "nosniff");
        sendControl(
            json(
                "type",
                "res_start",
                "id",
                id,
                "status",
                head.status,
                "statusText",
                head.statusText,
                "headers",
                headers));
        boolean noBody =
            "HEAD".equalsIgnoreCase(method)
                || head.status == 204
                || head.status == 304
                || head.status < 200
                || head.status == 101;
        if (!cancelled && !noBody) {
          String transferEncoding = head.headers.get("transfer-encoding");
          String lengthValue = head.headers.get("content-length");
          if (transferEncoding != null
              && transferEncoding.toLowerCase(java.util.Locale.US).contains("chunked")) {
            streamChunkedBody(in);
          } else if (lengthValue != null) {
            long length;
            try {
              length = Long.parseLong(lengthValue.trim());
            } catch (NumberFormatException e) {
              throw new IOException("Origin returned an invalid Content-Length");
            }
            streamFixedBody(in, length);
          } else {
            streamUntilEof(in);
          }
        }
        if (!cancelled) sendControl(json("type", "res_end", "id", id));
      } catch (Exception e) {
        if (!cancelled) sendError(safeMessage(e));
      } finally {
        Socket current = connection;
        if (current != null)
          try {
            current.close();
          } catch (Exception ignored) {
          }
        cleanupSpool();
        requests.remove(id, this);
      }
    }

    void streamFixedBody(InputStream in, long length) throws IOException, InterruptedException {
      byte[] buffer = new byte[BODY_BUFFER];
      long remaining = length;
      while (remaining > 0 && !cancelled) {
        int allowance = awaitCredit();
        if (allowance <= 0) return;
        int count =
            in.read(buffer, 0, (int) Math.min(Math.min(buffer.length, allowance), remaining));
        if (count < 0) throw new EOFException("Origin closed before the declared response length");
        if (count == 0) continue;
        sendBinary(BIN_RESPONSE_BODY, id, buffer, count);
        consumeCredit(count);
        remaining -= count;
      }
    }

    void streamUntilEof(InputStream in) throws IOException, InterruptedException {
      byte[] buffer = new byte[BODY_BUFFER];
      while (!cancelled) {
        int allowance = awaitCredit();
        if (allowance <= 0) return;
        int count = in.read(buffer, 0, Math.min(buffer.length, allowance));
        if (count < 0) return;
        if (count == 0) continue;
        sendBinary(BIN_RESPONSE_BODY, id, buffer, count);
        consumeCredit(count);
      }
    }

    void streamChunkedBody(InputStream in) throws IOException, InterruptedException {
      while (!cancelled) {
        String sizeLine = readAsciiLine(in, 8192);
        if (sizeLine == null) throw new EOFException("Origin closed during chunked response");
        int extension = sizeLine.indexOf(';');
        String sizeText = (extension >= 0 ? sizeLine.substring(0, extension) : sizeLine).trim();
        long size;
        try {
          size = Long.parseLong(sizeText, 16);
        } catch (NumberFormatException e) {
          throw new IOException("Origin returned an invalid chunk size");
        }
        if (size < 0 || size > (1L << 40))
          throw new IOException("Origin chunk size is out of range");
        if (size == 0) {
          String trailer;
          do {
            trailer = readAsciiLine(in, 8192);
          } while (trailer != null && !trailer.isEmpty());
          return;
        }
        streamFixedBody(in, size);
        int cr = in.read();
        int lf = in.read();
        if (cr != '\r' || lf != '\n')
          throw new IOException("Malformed chunked response terminator");
      }
    }

    void addCredit(long amount) {
      if (amount <= 0) return;
      synchronized (creditLock) {
        responseCredit = Math.min(responseCredit + amount, 2L * 1024 * 1024);
        creditLock.notifyAll();
      }
    }

    int awaitCredit() throws InterruptedException, IOException {
      long started = System.currentTimeMillis();
      synchronized (creditLock) {
        while (!cancelled && responseCredit <= 0) {
          long remaining = RESPONSE_IDLE_TIMEOUT_MS - (System.currentTimeMillis() - started);
          if (remaining <= 0)
            throw new SocketTimeoutException(
                "Visitor stopped receiving the Android-hosted response");
          creditLock.wait(Math.min(remaining, 10_000));
        }
        return (int) Math.min(responseCredit, BODY_BUFFER);
      }
    }

    void consumeCredit(long amount) {
      synchronized (creditLock) {
        responseCredit = Math.max(0, responseCredit - amount);
      }
    }

    void sendError(String message) {
      try {
        sendControl(json("type", "res_error", "id", id, "message", message));
      } catch (Exception ignored) {
      }
    }

    void cancel(String reason) {
      cancelled = true;
      synchronized (creditLock) {
        creditLock.notifyAll();
      }
      try {
        if (requestOutput != null) requestOutput.flush();
      } catch (Exception ignored) {
      }
      try {
        if (bodySpoolOutput != null) bodySpoolOutput.close();
      } catch (Exception ignored) {
      }
      cleanupSpool();
      Socket current = connection;
      if (current != null)
        try {
          current.close();
        } catch (Exception ignored) {
        }
    }

    void cleanupSpool() {
      File file = bodySpool;
      bodySpool = null;
      if (file != null && file.exists())
        try {
          file.delete();
        } catch (Exception ignored) {
        }
    }
  }

  private static final class ResponseHead {
    final int status;
    final String statusText;
    final Map<String, String> headers;
    final List<String> setCookies;

    ResponseHead(
        int status, String statusText, Map<String, String> headers, List<String> setCookies) {
      this.status = status;
      this.statusText = statusText;
      this.headers = headers;
      this.setCookies = setCookies;
    }
  }

  private static ResponseHead readResponseHead(InputStream in) throws IOException {
    String statusLine = readAsciiLine(in, 8192);
    if (statusLine == null || !statusLine.matches("HTTP/1\\.[01] [0-9]{3}(?: .*|$)")) {
      throw new IOException("Local Android server returned an invalid HTTP status line");
    }
    String[] parts = statusLine.split(" ", 3);
    int status;
    try {
      status = Integer.parseInt(parts[1]);
    } catch (NumberFormatException e) {
      throw new IOException("Local Android server returned an invalid status code");
    }
    String statusText = parts.length > 2 ? parts[2] : "";
    Map<String, String> headers = new HashMap<>();
    List<String> setCookies = new ArrayList<>();
    int total = statusLine.length();
    String line;
    while ((line = readAsciiLine(in, 8192)) != null && !line.isEmpty()) {
      total += line.length();
      if (total > 64 * 1024) throw new IOException("Origin response headers exceed 64 KiB");
      int colon = line.indexOf(':');
      if (colon <= 0) continue;
      String name = line.substring(0, colon).trim().toLowerCase(java.util.Locale.US);
      String value = line.substring(colon + 1).trim();
      if (name.isEmpty() || value.contains("\r") || value.contains("\n")) continue;
      if ("set-cookie".equals(name)) {
        setCookies.add(value);
      } else {
        String previous = headers.get(name);
        headers.put(name, previous == null ? value : previous + ", " + value);
      }
    }
    return new ResponseHead(status, statusText, headers, setCookies);
  }

  private static String readAsciiLine(InputStream in, int limit) throws IOException {
    ByteArrayOutputStream line = new ByteArrayOutputStream();
    int previous = -1;
    while (line.size() < limit) {
      int current = in.read();
      if (current < 0) return line.size() == 0 ? null : line.toString("ISO-8859-1");
      if (previous == '\r' && current == '\n') {
        byte[] data = line.toByteArray();
        return new String(data, 0, Math.max(0, data.length - 1), StandardCharsets.ISO_8859_1);
      }
      line.write(current);
      previous = current;
    }
    throw new IOException("HTTP header line exceeded the size limit");
  }

  private static JSONObject json(Object... keyValues) throws IOException {
    if (keyValues == null || (keyValues.length % 2) != 0)
      throw new IOException("Invalid relay control message");
    JSONObject object = new JSONObject();
    try {
      for (int i = 0; i < keyValues.length; i += 2)
        object.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
      return object;
    } catch (JSONException e) {
      throw new IOException("Could not encode relay control message", e);
    }
  }

  private void sendText(JSONObject message) throws IOException {
    sendFrame(OP_TEXT, message.toString().getBytes(StandardCharsets.UTF_8));
  }

  private void sendControl(JSONObject message) throws IOException {
    sendText(message);
  }

  private void sendBinary(int opcode, String requestId, byte[] payload, int length)
      throws IOException {
    byte[] id = requestId.getBytes(StandardCharsets.UTF_8);
    byte[] frame = new byte[3 + id.length + length];
    frame[0] = (byte) opcode;
    frame[1] = (byte) ((id.length >>> 8) & 0xff);
    frame[2] = (byte) (id.length & 0xff);
    System.arraycopy(id, 0, frame, 3, id.length);
    System.arraycopy(payload, 0, frame, 3 + id.length, length);
    sendFrame(OP_BINARY, frame);
  }

  private void sendFrame(int opcode, byte[] payload) throws IOException {
    DataOutputStream out = output;
    if (out == null) throw new IOException("WebSocket is not connected");
    if (payload.length > MAX_WS_FRAME)
      throw new IOException("Outgoing WebSocket frame is too large");
    synchronized (out) {
      out.writeByte(0x80 | (opcode & 0x0f));
      int length = payload.length;
      if (length < 126) out.writeByte(0x80 | length);
      else if (length <= 65535) {
        out.writeByte(0x80 | 126);
        out.writeShort(length);
      } else {
        out.writeByte(0x80 | 127);
        out.writeLong(length);
      }
      byte[] mask = new byte[4];
      random.nextBytes(mask);
      out.write(mask);
      for (int i = 0; i < payload.length; i++) out.writeByte(payload[i] ^ mask[i & 3]);
      out.flush();
    }
  }

  private static String readAsciiLine(BufferedInputStream in, int limit) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int previous = -1;
    while (out.size() < limit) {
      int current = in.read();
      if (current < 0) return out.size() == 0 ? null : out.toString("ISO-8859-1");
      if (previous == '\r' && current == '\n') {
        byte[] bytes = out.toByteArray();
        return new String(bytes, 0, Math.max(0, bytes.length - 1), StandardCharsets.ISO_8859_1);
      }
      out.write(current);
      previous = current;
    }
    throw new IOException("HTTP header line too long");
  }

  private static boolean isHopByHop(String name) {
    return "connection".equals(name)
        || "keep-alive".equals(name)
        || "proxy-connection".equals(name)
        || "proxy-authenticate".equals(name)
        || "proxy-authorization".equals(name)
        || "te".equals(name)
        || "trailer".equals(name)
        || "transfer-encoding".equals(name)
        || "upgrade".equals(name);
  }

  private static String join(List<String> values) {
    StringBuilder out = new StringBuilder();
    for (String value : values) {
      if (value == null) continue;
      if (out.length() > 0) out.append(", ");
      out.append(value);
    }
    return out.toString();
  }

  private static void closeQuietly(Closeable closeable) {
    if (closeable != null)
      try {
        closeable.close();
      } catch (Exception ignored) {
      }
  }

  private void closeCurrentSocket() {
    SSLSocket current = socket;
    socket = null;
    input = null;
    output = null;
    closeQuietly(current);
  }

  private void notifyState(String value) {
    if (listener != null) listener.onState(value);
  }

  private void notifyError(String value) {
    if (listener != null) listener.onError(value);
  }

  private static String safeMessage(Throwable error) {
    String message = error == null ? null : error.getMessage();
    if (message == null || message.trim().isEmpty()) return "Cloudflare connector error";
    return message
        .replaceAll("(?i)Bearer\\s+\\S+", "Bearer [redacted]")
        .replaceAll("(?i)token[=: ]+\\S+", "token=[redacted]");
  }
}
