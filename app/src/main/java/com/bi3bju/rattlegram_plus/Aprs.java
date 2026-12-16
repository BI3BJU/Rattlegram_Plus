package com.bi3bju.rattlegram_plus;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * APRS-IS network beacon client.
 *
 * High-level interface with internal worker threads:
 *  - Sending: builds packet, computes passcode, rotates through server pool,
 *    verified login, retries, comment length check.
 *  - Receiving: pass -1 read-only login, combined filter
 *    "s/|/| r/lat/lon/dist", parses packets, applies mode/radius/time filters.
 *
 * All callbacks are dispatched on the main thread so that background
 * receiving never blocks the UI.
 */
public class Aprs {

    private static final String TAG = "Aprs";

    // Server pool (same as demo.py)
    private static final String[] SERVERS = {
            "rotate.aprs2.net",
            "euro.aprs2.net",
            "noam.aprs2.net",
            "asia.aprs2.net",
            "china.aprs2.net"
    };
    private static final int PORT = 14580;

    // Root symbol is fixed
    private static final String SYMBOL = "|";

    // Allowed modes for receiving
    private static final String MODE_DIRECT = "Rattlegram_Plus_D";
    private static final String MODE_RELAY = "Rattlegram_Plus_R";

    // Frequency / tone ranges
    private static final int FREQ_MIN_KHZ = 3000;
    private static final int FREQ_MAX_KHZ = 999999;
    private static final double TONE_MIN_HZ = 50.0;
    private static final double TONE_MAX_HZ = 300.0;

    // Comment length limit
    private static final int COMMENT_MAX = 43;

    private static final Pattern FREQ6 = Pattern.compile("^\\d{6}$");
    private static final Pattern FIELD4 = Pattern.compile("^\\d{4}$");
    private static final Pattern BRACKETS = Pattern.compile("\\[([^\\]]*)\\]");

    // ------------------------------------------------------------------
    // Callback interface (always invoked on main thread)
    // ------------------------------------------------------------------
    public interface OnBeaconListener {
        /** Called when a network beacon is received and passes all filters. */
        void onBeaconReceived(ReceivedBeacon beacon);
        /** Called after a network beacon is sent successfully. */
        void onBeaconSent(SentBeacon beacon);
        /** Called for connection / login / send status messages. */
        void onAprsStatus(String message);
    }

    // ------------------------------------------------------------------
    // Data holders
    // ------------------------------------------------------------------
    public static class ReceivedBeacon {
        public String senderCall;
        public String mode;          // Rattlegram_Plus_D or Rattlegram_Plus_R
        public boolean isRelay;
        public int freqKhz;          // direct: downlink freq
        public double toneHz;        // 0 means none
        public int upFreqKhz;        // relay only
        public double upToneHz;      // 0 means none
        public int downFreqKhz;      // relay only
        public double downToneHz;    // 0 means none
        public int distanceKm;
        public long timestampMs;     // resolved UTC timestamp of the beacon
    }

    public static class SentBeacon {
        public String mode;
        public boolean isRelay;
        public int freqKhz;
        public double toneHz;
        public int upFreqKhz;
        public double upToneHz;
        public int downFreqKhz;
        public double downToneHz;
    }

    // ------------------------------------------------------------------
    // Configuration snapshot
    // ------------------------------------------------------------------
    public static class Config {
        public String callSign = "ANONYMOUS";
        public boolean sendEnabled = false;
        public boolean isRelay = false;
        public int freqKhz = 435000;
        public double toneHz = 0.0;
        public int upFreqKhz = 145990;
        public double upToneHz = 0.0;
        public int downFreqKhz = 437800;
        public double downToneHz = 0.0;
        public double lat = 0.0;
        public double lon = 0.0;
        public boolean recvEnabled = true;
        public int recvRadiusKm = 1;
        public int recvWindowMin = 10;
    }

    // ------------------------------------------------------------------
    // State
    // ------------------------------------------------------------------
    private final Context ctx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private OnBeaconListener listener;
    private Config config = new Config();

    // 当前接收连接与它使用的过滤器参数，用于位置变化后重建
    private volatile Socket recvSocket;
    private volatile double filterLat = 0, filterLon = 0;
    private volatile int filterRadius = -1;
    private volatile long lastFilterRefresh = 0;
    // 主动重建过滤器时置位，用于抑制随之而来的 "Socket is closed" 报错
    private volatile boolean filterRefreshInFlight = false;

    private Thread sendThread;
    private Thread recvThread;
    private volatile boolean sendRunning = false;
    private volatile boolean recvRunning = false;
    private volatile boolean shutdown = false;

    // Server rotation indices
    private int sendServerIdx = 0;
    private int recvServerIdx = 0;

    public Aprs(Context context) {
        // Application context for localized status messages.
        this.ctx = context.getApplicationContext();
    }

    public void setListener(OnBeaconListener l) {
        this.listener = l;
    }

    public void updateConfig(Config c) {
        this.config = c;
        maybeRefreshFilter();
    }

    // ------------------------------------------------------------------
    // Public high-level API
    // ------------------------------------------------------------------

    /** Start the sending worker thread. Sends one beacon immediately, then at interval. */
    public synchronized void startSending(long intervalMs) {
        if (sendRunning) return;
        sendRunning = true;
        shutdown = false;
        final long interval = Math.max(1000L, intervalMs);
        sendThread = new Thread(() -> sendLoop(interval), "AprsSend");
        sendThread.start();
    }

    public synchronized void stopSending() {
        sendRunning = false;
        if (sendThread != null) {
            sendThread.interrupt();
            sendThread = null;
        }
    }

    /** Start the receiving worker thread. */
    public synchronized void startReceiving() {
        if (recvRunning) return;
        if (!isUsableBeaconCall(config.callSign)) return;
        recvRunning = true;
        shutdown = false;
        recvThread = new Thread(this::recvLoop, "AprsRecv");
        recvThread.start();
    }

    public synchronized void stopReceiving() {
        recvRunning = false;
        if (recvThread != null) {
            recvThread.interrupt();
            recvThread = null;
        }
    }

    /**
     * 位置或过滤半径变化后重建 APRS 过滤器。
     *
     * 做法：关掉当前接收 socket，recvLoop 会捕获异常、轮换服务器并
     * 用最新的 lat/lon/dist 重新下发 #filter。30 秒内最多重建一次；
     * 移动距离不足半径一半（且小于 1 km）时不做任何事。
     */
    public void maybeRefreshFilter() {
        if (!recvRunning || shutdown) return;
        Socket s = recvSocket;
        if (s == null) return;
        Config c = config;
        boolean radiusChanged = c.recvRadiusKm != filterRadius;
        double threshold = Math.max(1.0, c.recvRadiusKm / 2.0);
        boolean moved = haversineKm(filterLat, filterLon, c.lat, c.lon) > threshold;
        if (!radiusChanged && !moved) return;
        long now = System.currentTimeMillis();
        if (now - lastFilterRefresh < 30000L) return;
        lastFilterRefresh = now;
        filterRefreshInFlight = true;
        try {
            s.close();
        } catch (Exception ignored) {
        }
        postStatus(ctx.getString(R.string.aprs_filter_refresh));
    }

    public synchronized void shutdown() {
        shutdown = true;
        stopSending();
        stopReceiving();
    }

    /** Send one beacon immediately (used for the first trigger). */
    public void sendOnce() {
        new Thread(() -> doSendOnce(), "AprsSendOnce").start();
    }

    // ------------------------------------------------------------------
    // Sending
    // ------------------------------------------------------------------

    private void sendLoop(long intervalMs) {
        while (sendRunning && !shutdown) {
            doSendOnce();
            long end = System.currentTimeMillis() + intervalMs;
            while (sendRunning && !shutdown && System.currentTimeMillis() < end) {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
    }

    private void doSendOnce() {
        try {
            Config c = config;
            if (Math.abs(c.lat) < 1e-6 && Math.abs(c.lon) < 1e-6) {
                postStatus(ctx.getString(R.string.aprs_no_position));
                return;
            }
            String call = (c.callSign == null) ? "" : c.callSign.trim();
            if (!isUsableBeaconCall(call)) {
                postStatus(ctx.getString(R.string.aprs_call_sign_invalid));
                return;
            }
            int passcode = calculatePasscode(call);

            int freqKhz;
            double toneHz;
            int upFreqKhz = 0, downFreqKhz = 0;
            double upToneHz = 0.0, downToneHz = 0.0;
            String mode;
            boolean isRelay = c.isRelay;

            if (isRelay) {
                mode = MODE_RELAY;
                upFreqKhz = c.upFreqKhz;
                upToneHz = c.upToneHz;
                downFreqKhz = c.downFreqKhz;
                downToneHz = c.downToneHz;
                freqKhz = downFreqKhz;
                toneHz = downToneHz;
            } else {
                mode = MODE_DIRECT;
                freqKhz = c.freqKhz;
                toneHz = c.toneHz;
            }

            String comment;
            if (isRelay) {
                // Relay now uses only one tone: [upFreq_downFreq_tone]
                comment = "[" + mode + "][" + formatFreqKhz(upFreqKhz) + "_"
                        + formatFreqKhz(downFreqKhz) + "_"
                        + toneToField(downToneHz) + "]";
            } else {
                comment = "[" + mode + "][" + formatFreqKhz(freqKhz) + "_"
                        + toneToField(toneHz) + "]";
            }

            if (comment.length() > COMMENT_MAX) {
                postStatus(ctx.getResources().getQuantityString(
                R.plurals.beacon_comment_too_long, COMMENT_MAX, COMMENT_MAX));
                return;
            }

            String pos = formatAprsPos(c.lat, c.lon);
            String ts = utcTimestamp();
            String packet = "/" + ts + pos + SYMBOL + comment;
            String line = call + ">APRS,TCPIP*:" + packet + "\r\n";

            boolean ok = trySend(call, passcode, line);
            if (ok) {
                SentBeacon sb = new SentBeacon();
                sb.mode = mode;
                sb.isRelay = isRelay;
                sb.freqKhz = freqKhz;
                sb.toneHz = toneHz;
                sb.upFreqKhz = upFreqKhz;
                sb.upToneHz = upToneHz;
                sb.downFreqKhz = downFreqKhz;
                sb.downToneHz = downToneHz;
                postSent(sb);
            } else {
                postStatus(ctx.getString(R.string.aprs_send_failed));
            }
        } catch (Exception e) {
            Log.w(TAG, "sendOnce error", e);
            postStatus(ctx.getString(R.string.aprs_send_error, String.valueOf(e.getMessage())));
        }
    }

    private boolean trySend(String call, int passcode, String line) {
        int attempts = SERVERS.length;
        for (int i = 0; i < attempts; i++) {
            String server = SERVERS[sendServerIdx % SERVERS.length];
            sendServerIdx = (sendServerIdx + 1) % SERVERS.length;
            Socket s = null;
            try {
                s = new Socket();
                s.connect(new InetSocketAddress(server, PORT), 8000);
                OutputStream out = s.getOutputStream();
                String login = "user " + call + " pass " + passcode
                        + " vers RattlegramPlus 1.0\r\n";
                out.write(login.getBytes(StandardCharsets.US_ASCII));
                out.flush();
                Thread.sleep(300);
                out.write(line.getBytes(StandardCharsets.US_ASCII));
                out.flush();
                Thread.sleep(500);
                return true;
            } catch (Exception e) {
                Log.w(TAG, "send to " + server + " failed: " + e.getMessage());
            } finally {
                try { if (s != null) s.close(); } catch (Exception ignored) {}
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Receiving
    // ------------------------------------------------------------------

    private void recvLoop() {
        while (recvRunning && !shutdown) {
            String server = SERVERS[recvServerIdx % SERVERS.length];
            Socket sock = null;
            BufferedReader reader = null;
            try {
                sock = new Socket();
                sock.connect(new InetSocketAddress(server, PORT), 10000);
                recvSocket = sock;
                OutputStream out = sock.getOutputStream();
                String login = "user " + config.callSign + " pass -1"
                        + " vers RattlegramPlus 1.0\r\n";
                out.write(login.getBytes(StandardCharsets.US_ASCII));
                out.flush();

                reader = new BufferedReader(new InputStreamReader(
                        sock.getInputStream(), StandardCharsets.US_ASCII));

                // Wait for logresp
                long deadline = System.currentTimeMillis() + 15000;
                String line;
                while (System.currentTimeMillis() < deadline) {
                    line = reader.readLine();
                    if (line == null) break;
                    if (line.startsWith("# logresp")) break;
                }

                // Combined filter
                String filter = "s/" + SYMBOL + "/" + SYMBOL
                        + " r/" + formatCoord(config.lat) + "/"
                        + formatCoord(config.lon) + "/"
                        + config.recvRadiusKm;
                out.write(("#filter " + filter + "\r\n").getBytes(StandardCharsets.US_ASCII));
                out.flush();

                filterLat = config.lat;
                filterLon = config.lon;
                filterRadius = config.recvRadiusKm;
                lastFilterRefresh = System.currentTimeMillis();
                filterRefreshInFlight = false;
                postStatus(ctx.getString(R.string.aprs_receiving, server, filter));

                while (recvRunning && !shutdown) {
                    line = reader.readLine();
                    if (line == null) {
                        postStatus(ctx.getString(R.string.aprs_closed, server));
                        break;
                    }
                    if (line.startsWith("#")) continue;
                    if (!line.contains(">")) continue;
                    handleLine(line);
                }
            } catch (Exception e) {
                if (recvRunning && !shutdown && !filterRefreshInFlight) {
                    postStatus(ctx.getString(R.string.aprs_recv_error, server, String.valueOf(e.getMessage())));
                }
            } finally {
                try { if (reader != null) reader.close(); } catch (Exception ignored) {}
                try { if (sock != null) sock.close(); } catch (Exception ignored) {}
                recvSocket = null;
            }
            recvServerIdx = (recvServerIdx + 1) % SERVERS.length;
            if (recvRunning && !shutdown) {
                try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
            }
        }
    }

    private void handleLine(String line) {
        try {
            int colon = line.indexOf(':');
            if (colon < 0) return;
            String src = line.substring(0, line.indexOf('>')).trim();
            String body = line.substring(colon + 1);

            if (!body.startsWith("/")) return;
            if (body.length() < 1 + 7 + 18 + 1) return;

            String ts = body.substring(1, 8);
            if (!ts.endsWith("z") || !isDigits(ts.substring(0, 6))) return;

            String pos = body.substring(8, 8 + 18);
            if (pos.charAt(8) != '/') return;

            double lat = parseAprsLat(pos.substring(0, 8));
            double lon = parseAprsLon(pos.substring(9, 18));
            if (Double.isNaN(lat) || Double.isNaN(lon)) return;

            String rest = body.substring(8 + 18);
            if (rest.isEmpty()) return;
            if (!rest.substring(0, 1).equals(SYMBOL)) return;
            String comment = rest.substring(1);

            // Reject comments longer than 43 printable ASCII characters.
            // The limit applies to everything after the root symbol '|'.
            // Spec v2.1: no spaces, exactly two bracket groups, nothing outside.
            if (comment.length() > COMMENT_MAX) return;
            for (int ci = 0; ci < comment.length(); ci++) {
                char cc = comment.charAt(ci);
                if (cc < 0x21 || cc > 0x7E) return;
            }

            // Extract bracketed fields
            Matcher m = BRACKETS.matcher(comment);
            java.util.List<String> fields = new java.util.ArrayList<>();
            while (m.find()) fields.add(m.group(1));
            if (fields.size() != 2) return;
            if (!BRACKETS.matcher(comment).replaceAll("").isEmpty()) return;

            String mode = fields.get(0);
            if (!mode.equals(MODE_DIRECT) && !mode.equals(MODE_RELAY)) return;

            boolean isRelay = mode.equals(MODE_RELAY);

            int freqKhz = 0;
            double toneHz = 0.0;
            int upFreqKhz = 0, downFreqKhz = 0;
            double upToneHz = 0.0, downToneHz = 0.0;

            if (isRelay) {
                String[] parts = fields.get(1).split("_", -1);
                // Relay: 3 fields — upFreq_downFreq[_tone].
                if (parts.length != 3) return;
                upFreqKhz = parseFreqField(parts[0]);
                downFreqKhz = parseFreqField(parts[1]);
                downToneHz = parseToneField(parts[2]);
                if (upFreqKhz < 0 || downFreqKhz < 0 || downToneHz < 0) return;
                upToneHz = 0.0;
                freqKhz = downFreqKhz;
                toneHz = downToneHz;
            } else {
                String[] parts = fields.get(1).split("_", -1);
                // Direct: 2 fields — freq_tone.
                if (parts.length != 2) return;
                freqKhz = parseFreqField(parts[0]);
                toneHz = parseToneField(parts[1]);
                if (freqKhz < 0 || toneHz < 0) return;
            }

            // Resolve timestamp
            int day = Integer.parseInt(ts.substring(0, 2));
            int hour = Integer.parseInt(ts.substring(2, 4));
            int minute = Integer.parseInt(ts.substring(4, 6));
            long tsMs = resolveUtcMillis(day, hour, minute);

            // Time filter
            long now = System.currentTimeMillis();
            long windowMs = config.recvWindowMin * 60L * 1000L;
            if (windowMs > 0 && now - tsMs > windowMs) return;

            // Radius filter
            double dist = haversineKm(config.lat, config.lon, lat, lon);
            if (dist > config.recvRadiusKm) return;

            // 不过滤本机呼号的信标（支持自发自收测试）。

            ReceivedBeacon rb = new ReceivedBeacon();
            rb.senderCall = src;
            rb.mode = mode;
            rb.isRelay = isRelay;
            rb.freqKhz = freqKhz;
            rb.toneHz = toneHz;
            rb.upFreqKhz = upFreqKhz;
            rb.upToneHz = upToneHz;
            rb.downFreqKhz = downFreqKhz;
            rb.downToneHz = downToneHz;
            rb.distanceKm = (int) Math.round(dist);
            rb.timestampMs = tsMs;

            postReceived(rb);
        } catch (Exception e) {
            Log.w(TAG, "parse error: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static boolean isDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    /** 6 位 kHz 频率字段；非法返回 -1。 */
    private static int parseFreqField(String s) {
        if (s == null || !FREQ6.matcher(s).matches()) return -1;
        int v = Integer.parseInt(s);
        if (v < FREQ_MIN_KHZ || v > FREQ_MAX_KHZ) return -1;
        return v;
    }

    /** 4 位 0.1 Hz 亚音字段；空串表示无亚音返回 0；非法返回 -1。 */
    private static double parseToneField(String s) {
        if (s == null || s.isEmpty()) return 0.0;
        if (!FIELD4.matcher(s).matches()) return -1.0;
        int v = Integer.parseInt(s);
        if (v < (int) Math.round(TONE_MIN_HZ * 10) || v > (int) Math.round(TONE_MAX_HZ * 10)) return -1.0;
        return v / 10.0;
    }

    /** APRS 信标要求呼号长度 3–9 位。 */
    private static boolean isUsableBeaconCall(String s) {
        if (s == null) return false;
        s = s.trim();
        return s.length() >= 3 && s.length() <= 9;
    }

    /** 6 位 kHz 频率字段（左补 0）。 */
    private static String formatFreqKhz(int khz) {
        return String.format(Locale.US, "%06d", khz);
    }

    /** 4 位 0.1 Hz 亚音字段（左补 0）；空串表示无亚音。 */
    private static String toneToField(double toneHz) {
        if (toneHz <= 0.0) return "";
        long tenths = Math.round(toneHz * 10.0);
        return String.format(Locale.US, "%04d", tenths);
    }

    private static String formatCoord(double v) {
        return String.format(Locale.US, "%.5f", v);
    }

    private static String utcTimestamp() {
        SimpleDateFormat f = new SimpleDateFormat("ddHHmm'z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    private static String formatAprsPos(double lat, double lon) {
        return formatLat(lat) + "/" + formatLon(lon);
    }

    private static String formatLat(double v) {
        String hemi = v >= 0 ? "N" : "S";
        v = Math.abs(v);
        int deg = (int) v;
        double minutes = (v - deg) * 60.0;
        if (minutes >= 60.0) { minutes -= 60.0; deg += 1; }
        return String.format(Locale.US, "%02d%05.2f%s", deg, minutes, hemi);
    }

    private static String formatLon(double v) {
        String hemi = v >= 0 ? "E" : "W";
        v = Math.abs(v);
        int deg = (int) v;
        double minutes = (v - deg) * 60.0;
        if (minutes >= 60.0) { minutes -= 60.0; deg += 1; }
        return String.format(Locale.US, "%03d%05.2f%s", deg, minutes, hemi);
    }

    private static double parseAprsLat(String s) {
        try {
            String hemi = s.substring(7);
            String num = s.substring(0, 7);
            int dot = num.indexOf('.');
            if (dot < 2) return Double.NaN;
            int deg = Integer.parseInt(num.substring(0, dot - 2));
            double min = Double.parseDouble(num.substring(dot - 2));
            double v = deg + min / 60.0;
            return hemi.equals("S") ? -v : v;
        } catch (Exception e) { return Double.NaN; }
    }

    private static double parseAprsLon(String s) {
        try {
            String hemi = s.substring(8);
            String num = s.substring(0, 8);
            int dot = num.indexOf('.');
            if (dot < 3) return Double.NaN;
            int deg = Integer.parseInt(num.substring(0, dot - 2));
            double min = Double.parseDouble(num.substring(dot - 2));
            double v = deg + min / 60.0;
            return hemi.equals("W") ? -v : v;
        } catch (Exception e) { return Double.NaN; }
    }

    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2 - lat1);
        double dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    private static long resolveUtcMillis(int day, int hour, int minute) {
        java.util.Calendar now = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        int y = now.get(java.util.Calendar.YEAR);
        int m = now.get(java.util.Calendar.MONTH) + 1;
        int nowDay = now.get(java.util.Calendar.DAY_OF_MONTH);
        if (day > nowDay) {
            if (m == 1) { m = 12; y -= 1; } else { m -= 1; }
        }
        java.util.Calendar c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m - 1, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static int calculatePasscode(String call) {
        String base = call.toUpperCase(Locale.US);
        int dash = base.indexOf('-');
        if (dash >= 0) base = base.substring(0, dash);
        if (base.length() % 2 != 0) base += "\0";
        int h = 0x73E2;
        for (int i = 0; i < base.length(); i += 2) {
            h ^= base.charAt(i) << 8;
            h ^= base.charAt(i + 1);
        }
        return h & 0x7FFF;
    }

    // ------------------------------------------------------------------
    // Main-thread dispatch
    // ------------------------------------------------------------------

    private void postStatus(final String msg) {
        mainHandler.post(() -> {
            if (listener != null) listener.onAprsStatus(msg);
        });
    }

    private void postReceived(final ReceivedBeacon rb) {
        mainHandler.post(() -> {
            if (listener != null) listener.onBeaconReceived(rb);
        });
    }

    private void postSent(final SentBeacon sb) {
        mainHandler.post(() -> {
            if (listener != null) listener.onBeaconSent(sb);
        });
    }
}