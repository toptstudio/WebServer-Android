package studio.topt.webserver.server;

import studio.topt.webserver.GlobalVars;
import studio.topt.webserver.util.AppLogger;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A tiny authoritative-for-our-own-names DNS server, reachable on the LAN once
 * RootHelper.setupDnsPortForwarding() redirects the real port 53 to
 * {@link #INTERNAL_PORT}. Binding UDP/53 directly is not possible for a normal
 * (non-root) app on Android - see RootHelper for the redirect this depends on.
 *
 * For a query matching a configured, enabled custom domain: answers with this
 * device's current LAN IP (A records only; other types get a NOERROR/no-answer
 * reply so the client doesn't hang waiting on a name that does exist).
 * For anything else: forwarded verbatim to a public resolver and the reply is
 * relayed back, so a guest that points its DNS at this device doesn't lose
 * ordinary internet name resolution (when this device has upstream access -
 * if it doesn't, the forward simply times out, same as querying any other
 * unreachable DNS server).
 *
 * Parsing is deliberately defensive: this reads raw bytes from other devices
 * on the network, so a malformed or hostile packet must never be able to
 * throw an uncaught exception out of the receive loop or read out of bounds.
 */
public class LocalDnsServer extends Thread {
    private static final String TAG = "LocalDnsServer";
    public static final int INTERNAL_PORT = 5353;

    private static final int TYPE_A = 1;
    private static final int DEFAULT_TTL = 60;
    private static final int UPSTREAM_TIMEOUT_MS = 3000;
    private static final String DEFAULT_UPSTREAM_DNS = "8.8.8.8";
    private static final int MAX_PACKET_SIZE = 4096;

    private final DatagramSocket socket;
    private volatile boolean running = true;

    // DNS packets can arrive from every device on the LAN. An unbounded thread per
    // packet lets one noisy client exhaust the phone's memory/thread limit. Keep a
    // small bounded worker pool; when saturated, drop requests so clients retry.
    private final ThreadPoolExecutor packetWorkers = new ThreadPoolExecutor(
            2, 4, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
            new ThreadFactory() {
                private final AtomicInteger nextId = new AtomicInteger(1);
                @Override public Thread newThread(Runnable task) {
                    Thread thread = new Thread(task, "DnsHandler-" + nextId.getAndIncrement());
                    thread.setDaemon(true);
                    return thread;
                }
            }, new ThreadPoolExecutor.AbortPolicy());

    /** Binds immediately so callers can catch a bind failure the same way they do for Server(). */
    public LocalDnsServer(String bindIp) throws IOException {
        DatagramSocket s = new DatagramSocket(null);
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(InetAddress.getByName(bindIp), INTERNAL_PORT));
        this.socket = s;
    }

    @Override
    public void run() {
        while (running) {
            try {
                byte[] recvBuf = new byte[MAX_PACKET_SIZE];
                DatagramPacket packet = new DatagramPacket(recvBuf, recvBuf.length);
                socket.receive(packet);
                final byte[] data = Arrays.copyOf(packet.getData(), packet.getLength());
                final InetAddress clientAddr = packet.getAddress();
                final int clientPort = packet.getPort();
                // Off the receive loop immediately so one slow upstream forward can't
                // delay answering the next (possibly local, instant) query. A bounded
                // pool prevents unbounded thread creation under packet floods.
                try {
                    packetWorkers.execute(() -> handlePacket(data, clientAddr, clientPort));
                } catch (RejectedExecutionException overloaded) {
                    // Drop on overload; clients normally retry DNS requests.
                }
            } catch (IOException e) {
                if (!running) break;
                AppLogger.log(TAG, "DNS receive failed", e);
            } catch (Exception e) {
                // A single malformed packet must never kill the accept loop.
                AppLogger.log(TAG, "Unexpected DNS handling error", e);
            }
        }
    }

    public void stopServer() {
        running = false;
        try { socket.close(); } catch (Exception ignored) {}
        packetWorkers.shutdownNow();
    }

    private void handlePacket(byte[] data, InetAddress clientAddr, int clientPort) {
        ParsedQuery q;
        try {
            q = parseQuery(data);
        } catch (Exception e) {
            q = null;
        }
        if (q == null) return; // Not something we understand - drop it, client will retry or time out.

        CustomDomainManager.DomainEntry entry = CustomDomainManager.match(GlobalVars.appContext, q.qname);
        if (entry != null) {
            String ip = (q.qtype == TYPE_A) ? GlobalVars.ip : null;
            byte[] response = buildResponse(data, q, ip);
            if (response != null) sendResponse(response, clientAddr, clientPort);
            return;
        }

        forwardUpstream(data, clientAddr, clientPort);
    }

    private void forwardUpstream(byte[] queryData, InetAddress clientAddr, int clientPort) {
        try (DatagramSocket upstreamSocket = new DatagramSocket()) {
            upstreamSocket.setSoTimeout(UPSTREAM_TIMEOUT_MS);
            InetAddress upstream = resolveUpstreamAddress();
            upstreamSocket.send(new DatagramPacket(queryData, queryData.length, upstream, 53));

            byte[] respBuf = new byte[MAX_PACKET_SIZE];
            DatagramPacket respPacket = new DatagramPacket(respBuf, respBuf.length);
            upstreamSocket.receive(respPacket);

            sendResponse(Arrays.copyOf(respPacket.getData(), respPacket.getLength()), clientAddr, clientPort);
        } catch (Exception e) {
            // Upstream unreachable/timed out (e.g. no mobile data right now) - nothing
            // to relay back; the guest's own resolver handles the timeout normally.
        }
    }

    private void sendResponse(byte[] data, InetAddress addr, int port) {
        try {
            if (socket.isClosed()) return;
            socket.send(new DatagramPacket(data, data.length, addr, port));
        } catch (IOException ignored) {}
    }

    // Matches a dotted-decimal IPv4 literal. Upstream is deliberately restricted to IP
    // literals (not hostnames): resolving a *hostname* for "the DNS server to use" would
    // itself need a DNS lookup, and InetAddress.getByName() on a non-literal would silently
    // fall through to the device's normal resolver - defeating the point of the setting and
    // adding a blocking network hop to every forwarded query.
    private static final java.util.regex.Pattern IPV4_LITERAL = java.util.regex.Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1?\\d?\\d)(\\.(25[0-5]|2[0-4]\\d|1?\\d?\\d)){3}$");

    private InetAddress resolveUpstreamAddress() {
        String configured = GlobalVars.dnsUpstream;
        if (configured != null) configured = configured.trim();
        String candidate = (configured != null && IPV4_LITERAL.matcher(configured).matches())
                ? configured : DEFAULT_UPSTREAM_DNS;
        try {
            return InetAddress.getByName(candidate);
        } catch (Exception e) {
            try {
                return InetAddress.getByName(DEFAULT_UPSTREAM_DNS);
            } catch (Exception fallbackFailed) {
                // getByName() on a hardcoded numeric literal only throws if something is
                // deeply wrong with the platform's own address parsing; there's genuinely
                // nothing more we can fall back to at that point.
                throw new RuntimeException("Unable to resolve any upstream DNS address", fallbackFailed);
            }
        }
    }

    // ---- Minimal DNS message parsing/building (RFC 1035), question-section only ----

    private static final class ParsedQuery {
        int id;
        String qname;
        int qtype;
        int questionEnd; // byte offset immediately after QCLASS
    }

    private static ParsedQuery parseQuery(byte[] data) {
        if (data.length < 12) return null;
        int qdcount = ((data[4] & 0xFF) << 8) | (data[5] & 0xFF);
        if (qdcount < 1) return null;

        int[] endOffset = new int[1];
        String name = parseName(data, 12, endOffset);
        if (name == null) return null;

        int pos = endOffset[0];
        if (pos + 4 > data.length) return null;

        ParsedQuery q = new ParsedQuery();
        q.id = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
        q.qname = name.toLowerCase(Locale.ROOT);
        q.qtype = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
        q.questionEnd = pos + 4; // qtype(2) + qclass(2)
        return q;
    }

    /** Reads a sequence of length-prefixed labels starting at offset. Bounded and never throws. */
    private static String parseName(byte[] data, int offset, int[] endOffsetOut) {
        StringBuilder name = new StringBuilder();
        int pos = offset;
        int iterations = 0;
        while (pos < data.length && iterations < 128) {
            iterations++;
            int len = data[pos] & 0xFF;
            if (len == 0) {
                pos++;
                break;
            }
            if ((len & 0xC0) == 0xC0) {
                // Compression pointer in a question section is not something a normal
                // client sends; stop rather than resolve it, and let the caller treat
                // this query as unparseable.
                return null;
            }
            pos++;
            if (pos + len > data.length) return null;
            if (name.length() > 0) name.append('.');
            name.append(new String(data, pos, len, StandardCharsets.US_ASCII));
            pos += len;
        }
        if (endOffsetOut != null) endOffsetOut[0] = pos;
        return name.toString();
    }

    /**
     * Builds a NOERROR response. If ipAddress is a valid dotted-quad, includes one A
     * record; otherwise the response has zero answers (name exists, nothing of this type).
     */
    private static byte[] buildResponse(byte[] originalQuery, ParsedQuery q, String ipAddress) {
        byte[] ipBytes = null;
        if (ipAddress != null) {
            String[] parts = ipAddress.split("\\.");
            if (parts.length == 4) {
                byte[] candidate = new byte[4];
                boolean ok = true;
                for (int i = 0; i < 4; i++) {
                    try {
                        int v = Integer.parseInt(parts[i]);
                        if (v < 0 || v > 255) { ok = false; break; }
                        candidate[i] = (byte) v;
                    } catch (NumberFormatException e) {
                        ok = false;
                        break;
                    }
                }
                if (ok) ipBytes = candidate;
            }
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((q.id >> 8) & 0xFF);
        out.write(q.id & 0xFF);

        int requestFlagsHigh = originalQuery[2] & 0xFF;
        int rd = requestFlagsHigh & 0x01;
        out.write(0x80 | 0x04 | rd); // QR=1, AA=1, RD copied from request
        out.write(0x80);             // RA=1, RCODE=0 (NOERROR)

        out.write(0); out.write(1); // QDCOUNT=1
        out.write(0); out.write(ipBytes != null ? 1 : 0); // ANCOUNT
        out.write(0); out.write(0); // NSCOUNT
        out.write(0); out.write(0); // ARCOUNT

        out.write(originalQuery, 12, q.questionEnd - 12); // echo the question verbatim

        if (ipBytes != null) {
            out.write(0xC0); out.write(0x0C); // NAME = pointer to offset 12 (the question's QNAME)
            out.write(0); out.write(1);       // TYPE = A
            out.write(0); out.write(1);       // CLASS = IN
            out.write((DEFAULT_TTL >> 24) & 0xFF);
            out.write((DEFAULT_TTL >> 16) & 0xFF);
            out.write((DEFAULT_TTL >> 8) & 0xFF);
            out.write(DEFAULT_TTL & 0xFF);
            out.write(0); out.write(4); // RDLENGTH=4
            out.write(ipBytes, 0, 4);
        }
        return out.toByteArray();
    }
}
