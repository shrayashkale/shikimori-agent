package com.shikimori.assistant;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Shikimori cloud voice (v1.5): Microsoft Edge read-aloud neural TTS.
 * Free, no account, no API key — but unofficial, with no uptime
 * guarantee, so every failure falls back to the phone's own voice
 * (see AssistantTts). Pure Java: TLS socket + a small hand-rolled
 * WebSocket client (handshake, masked frames, ping/pong,
 * fragmentation), zero dependencies. Verified live 20 Dec 2026:
 * en-US-AnaNeural with +8Hz / -5% prosody returns a 48 kbps MP3.
 */
final class EdgeTtsClient {
    /** Cloud voices offered in Settings: {id, label, description}. */
    static final String[][] VOICES = {
            {"en-US-AnaNeural", "Ana", "Cute and sweet — my cloud voice"},
            {"en-IN-NeerjaNeural", "Neerja", "Indian English, warm and clear"},
            {"en-US-EmmaMultilingualNeural", "Emma", "Soft and gentle"},
            {"en-US-AriaNeural", "Aria", "Bright and expressive"},
            {"en-US-JennyNeural", "Jenny", "Friendly and natural"},
    };
    static final String DEFAULT_VOICE = VOICES[0][0];

    private static final String HOST = "speech.platform.bing.com";
    private static final int MAX_AUDIO_BYTES = 5 * 1024 * 1024;
    private static final SecureRandom RANDOM = new SecureRandom();

    private EdgeTtsClient() {}

    /**
     * Synthesize text to MP3 bytes. Throws on any failure; the caller
     * falls back to device TTS. Overall budget is deadlineMs.
     */
    static byte[] synthesize(String text, String voiceId, long deadlineMs) throws Exception {
        long deadline = System.currentTimeMillis() + deadlineMs;
        String connectionId = UUID.randomUUID().toString().replace("-", "");
        String path = "/consumer/speech/synthesize/readaloud/edge/v1"
                + "?TrustedClientToken=" + EdgeDrm.TRUSTED_CLIENT_TOKEN
                + "&Sec-MS-GEC=" + EdgeDrm.generateSecMsGec(System.currentTimeMillis() / 1000)
                + "&Sec-MS-GEC-Version=" + EdgeDrm.SEC_MS_GEC_VERSION
                + "&ConnectionId=" + connectionId;

        Socket raw = openSocket(deadline);
        try {
            SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
            SSLSocket socket = (SSLSocket) factory.createSocket(raw, HOST, 443, true);
            SSLParameters params = socket.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(params);
            socket.setSoTimeout(remaining(deadline));
            socket.startHandshake();
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = socket.getOutputStream();

            handshake(socket, in, out, path, deadline);
            sendText(out, speechConfigMessage());
            sendText(out, ssmlMessage(text, voiceId));
            byte[] audio = readAudio(socket, in, out, deadline);
            try { sendFrame(out, 0x8, new byte[0]); } catch (Exception ignored) {}
            if (audio.length == 0) throw new IOException("Cloud voice returned no audio");
            return audio;
        } finally {
            try { raw.close(); } catch (Exception ignored) {}
        }
    }

    /** Direct socket, or via an HTTPS proxy if one is configured (desktop tests). */
    private static Socket openSocket(long deadline) throws IOException {
        String proxyHost = System.getProperty("https.proxyHost");
        Socket socket = new Socket();
        int timeout = Math.min(4000, remaining(deadline));
        if (proxyHost == null || proxyHost.isEmpty()) {
            socket.connect(new InetSocketAddress(HOST, 443), timeout);
            return socket;
        }
        int proxyPort = Integer.getInteger("https.proxyPort", 3128);
        socket.connect(new InetSocketAddress(proxyHost, proxyPort), timeout);
        socket.setSoTimeout(remaining(deadline));
        StringBuilder req = new StringBuilder("CONNECT " + HOST + ":443 HTTP/1.1\r\n"
                + "Host: " + HOST + ":443\r\n"
                + "User-Agent: Mozilla/5.0\r\n"
                + "Proxy-Connection: Keep-Alive\r\n");
        String user = System.getProperty("https.proxyUser");
        String pass = System.getProperty("https.proxyPassword");
        if (user != null && pass != null) {
            String basic = java.util.Base64.getEncoder().encodeToString(
                    (user + ":" + pass).getBytes(StandardCharsets.UTF_8));
            req.append("Proxy-Authorization: Basic ").append(basic).append("\r\n");
        }
        req.append("\r\n");
        OutputStream out = socket.getOutputStream();
        out.write(req.toString().getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String status = readHeaderBlock(socket.getInputStream());
        if (!status.contains(" 200")) {
            throw new IOException("Proxy CONNECT failed: " + status.split("\r\n", 2)[0]);
        }
        return socket;
    }

    private static void handshake(Socket socket, InputStream in, OutputStream out,
                                  String path, long deadline) throws IOException {
        byte[] nonce = new byte[16];
        RANDOM.nextBytes(nonce);
        String key = java.util.Base64.getEncoder().encodeToString(nonce);
        String muid = randomHex(16);
        String req = "GET " + path + " HTTP/1.1\r\n"
                + "Host: " + HOST + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "Origin: chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold\r\n"
                + "Cookie: muid=" + muid + ";\r\n"
                + "User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
                + " (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0\r\n"
                + "Pragma: no-cache\r\n"
                + "Cache-Control: no-cache\r\n"
                + "Accept-Encoding: gzip, deflate, br\r\n"
                + "Accept-Language: en-US,en;q=0.9\r\n"
                + "\r\n";
        socket.setSoTimeout(remaining(deadline));
        out.write(req.getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String headers = readHeaderBlock(in);
        String statusLine = headers.split("\r\n", 2)[0];
        if (!statusLine.contains(" 101")) {
            throw new IOException("Cloud voice handshake failed: " + statusLine);
        }
    }

    private static String readHeaderBlock(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int matched = 0;
        while (buf.size() < 16384) {
            int b = in.read();
            if (b < 0) break;
            buf.write(b);
            matched = (b == "\r\n\r\n".charAt(matched)) ? matched + 1
                    : (b == '\r' ? 1 : 0);
            if (matched == 4) break;
        }
        return buf.toString(StandardCharsets.US_ASCII.name());
    }

    private static String dateString() {
        SimpleDateFormat fmt = new SimpleDateFormat(
                "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
                Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private static String speechConfigMessage() {
        return "X-Timestamp:" + dateString() + "\r\n"
                + "Content-Type:application/json; charset=utf-8\r\n"
                + "Path:speech.config\r\n\r\n"
                + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":"
                + "{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},"
                + "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}";
    }

    private static String ssmlMessage(String text, String voiceId) {
        String[] parts = voiceId.split("-");
        String lang = parts.length >= 2 ? parts[0] + "-" + parts[1] : "en-US";
        String shortName = parts[parts.length - 1];
        String ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis'"
                + " xml:lang='" + lang + "'>"
                + "<voice name='Microsoft Server Speech Text to Speech Voice ("
                + lang + ", " + shortName + ")'>"
                + "<prosody pitch='+8Hz' rate='-5%' volume='+0%'>"
                + escapeXml(text)
                + "</prosody></voice></speak>";
        return "X-RequestId:" + UUID.randomUUID().toString().replace("-", "") + "\r\n"
                + "Content-Type:application/ssml+xml\r\n"
                + "X-Timestamp:" + dateString() + "Z\r\n"
                + "Path:ssml\r\n\r\n" + ssml;
    }

    private static String escapeXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static void sendText(OutputStream out, String text) throws IOException {
        sendFrame(out, 0x1, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Client frames must be masked (RFC 6455). */
    private static void sendFrame(OutputStream out, int opcode, byte[] payload)
            throws IOException {
        ByteArrayOutputStream frame = new ByteArrayOutputStream();
        frame.write(0x80 | opcode);
        int len = payload.length;
        if (len < 126) {
            frame.write(0x80 | len);
        } else if (len < 65536) {
            frame.write(0x80 | 126);
            frame.write((len >>> 8) & 0xFF);
            frame.write(len & 0xFF);
        } else {
            frame.write(0x80 | 127);
            for (int i = 7; i >= 0; i--) frame.write((int) ((len >>> (8 * i)) & 0xFF));
        }
        byte[] mask = new byte[4];
        RANDOM.nextBytes(mask);
        frame.write(mask);
        for (int i = 0; i < len; i++) frame.write(payload[i] ^ mask[i % 4]);
        out.write(frame.toByteArray());
        out.flush();
    }

    private static byte[] readAudio(Socket socket, InputStream in, OutputStream out,
                                    long deadline) throws IOException {
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        ByteArrayOutputStream fragment = null;
        int fragmentOpcode = -1;
        while (true) {
            socket.setSoTimeout(remaining(deadline));
            int b0 = in.read();
            int b1 = in.read();
            if (b0 < 0 || b1 < 0) break;                 // server closed
            boolean fin = (b0 & 0x80) != 0;
            int opcode = b0 & 0x0F;
            boolean masked = (b1 & 0x80) != 0;
            long len = b1 & 0x7F;
            if (len == 126) len = (readByte(in) << 8) | readByte(in);
            else if (len == 127) {
                len = 0;
                for (int i = 0; i < 8; i++) len = (len << 8) | readByte(in);
            }
            if (len > MAX_AUDIO_BYTES) throw new IOException("Cloud voice frame too large");
            byte[] mask = masked ? readExact(in, 4) : null;
            byte[] payload = readExact(in, (int) len);
            if (mask != null) {
                for (int i = 0; i < payload.length; i++) payload[i] ^= mask[i % 4];
            }
            if (opcode == 0x9) {                          // ping -> pong
                sendFrame(out, 0xA, payload);
                continue;
            }
            if (opcode == 0x8) break;                     // close
            if (opcode == 0x0) {                          // continuation
                if (fragment != null) fragment.write(payload);
                if (!fin) continue;
                opcode = fragmentOpcode;
                payload = fragment == null ? new byte[0] : fragment.toByteArray();
                fragment = null;
            } else if (!fin) {
                fragment = new ByteArrayOutputStream();
                fragment.write(payload);
                fragmentOpcode = opcode;
                continue;
            }
            if (opcode == 0x1) {                          // text control message
                String msg = new String(payload, StandardCharsets.UTF_8);
                if (msg.contains("Path:turn.end")) break;
            } else if (opcode == 0x2 && payload.length >= 2) {
                // Binary frame: 2-byte big-endian header length, headers, audio.
                int headerLen = ((payload[0] & 0xFF) << 8) | (payload[1] & 0xFF);
                if (2 + headerLen <= payload.length) {
                    String header = new String(payload, 2, headerLen,
                            StandardCharsets.US_ASCII);
                    if (header.contains("Path:audio")) {
                        audio.write(payload, 2 + headerLen,
                                payload.length - 2 - headerLen);
                        if (audio.size() > MAX_AUDIO_BYTES) {
                            throw new IOException("Cloud voice audio too large");
                        }
                    }
                }
            }
        }
        return audio.toByteArray();
    }

    private static int readByte(InputStream in) throws IOException {
        int b = in.read();
        if (b < 0) throw new IOException("Cloud voice connection closed early");
        return b;
    }

    private static byte[] readExact(InputStream in, int n) throws IOException {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new IOException("Cloud voice connection closed early");
            off += r;
        }
        return buf;
    }

    private static int remaining(long deadline) throws IOException {
        long ms = deadline - System.currentTimeMillis();
        if (ms <= 0) throw new IOException("Cloud voice timed out");
        return (int) Math.min(ms, 30000);
    }

    private static String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        StringBuilder sb = new StringBuilder(bytes * 2);
        for (byte v : b) sb.append(String.format(Locale.US, "%02X", v & 0xFF));
        return sb.toString();
    }
}
