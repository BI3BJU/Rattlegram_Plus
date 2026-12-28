package com.bi3bju.rattlegram_plus;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * Builds the pin title and the map URIs used when a location message is opened.
 */
final class MapLinks {
    private MapLinks() {
    }

    /**
     * Pin title: "CALLSIGN[note]" when a contact note is present, "CALLSIGN" otherwise.
     * A missing call sign falls back to the supplied location label.
     */
    static String pinTitle(String callSign, String note, String defaultLabel) {
        String call = callSign == null ? "" : callSign.trim();
        String noteText = note == null ? "" : note.trim();
        String title = call;
        if (!call.isEmpty() && !noteText.isEmpty())
            title = call + "[" + noteText + "]";
        if (title.isEmpty())
            title = defaultLabel == null ? "" : defaultLabel;
        return title;
    }

    static String geoUri(double lat, double lng, String label) {
        return String.format(Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                lat, lng, lat, lng, geoLabel(label));
    }

    /**
     * The q= label of a geo: URI is shown verbatim by common Android map apps
     * (for example Amap), which do not decode %XX sequences. Keep the contact
     * note readable and only replace characters that would break the URI.
     */
    private static String geoLabel(String label) {
        if (label == null)
            return "";
        StringBuilder out = new StringBuilder(label.length());
        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            switch (c) {
                case '%': out.append('％'); break;
                case '#': out.append('＃'); break;
                case '&': out.append('＆'); break;
                case ')': out.append('）'); break;
                case '+': out.append('＋'); break;
                case '\n':
                case '\r': out.append(' '); break;
                default: out.append(c);
            }
        }
        return out.toString();
    }

    static String bingUrl(double lat, double lng, String label) {
        // The point format uses '_' for fields and '~' for item separators. Replace
        // them in the visible title so they are not parsed as extra fields.
        String bingLabel = label == null ? "" : label.replace("_", " ").replace("~", " ");
        String point = String.format(Locale.US,
                "point.%.6f_%.6f_%s", lat, lng, encode(bingLabel));
        return String.format(Locale.US,
                "https://www.bing.com/maps/default.aspx?cp=%.6f~%.6f&lvl=16&style=r&sp=%s",
                lat, lng, point);
    }

    /**
     * Percent-encodes a URL component for the Bing fallback. Spaces become %20
     * rather than '+', which keeps the point title readable in a browser URL.
     */
    private static String encode(String value) {
        if (value == null)
            return "";
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return value; // UTF-8 is always available on Android.
        }
    }
}
