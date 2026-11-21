package com.glassmail;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure-Java helpers that turn raw email headers and body text into display strings. */
final class MailParser {
    private MailParser() { }

    // ---- headers ----------------------------------------------------------------------------------

    /** Parses a header block (with folded lines) into lower-case name to value. */
    static Map<String, String> headers(String block) {
        Map<String, String> map = new HashMap<>();
        String name = null;
        StringBuilder value = new StringBuilder();
        for (String line : block.split("\r?\n")) {
            if (line.isEmpty()) {
                break;
            }
            if ((line.charAt(0) == ' ' || line.charAt(0) == '\t') && name != null) {
                value.append(' ').append(line.trim());
                continue;
            }
            if (name != null && !map.containsKey(name)) {
                map.put(name, value.toString().trim());
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                name = null;
                continue;
            }
            name = line.substring(0, colon).trim().toLowerCase(Locale.US);
            value = new StringBuilder(line.substring(colon + 1).trim());
        }
        if (name != null && !map.containsKey(name)) {
            map.put(name, value.toString().trim());
        }
        return map;
    }

    private static final Pattern ENC_WORD = Pattern.compile("=\\?([^?]+)\\?([bBqQ])\\?([^?]*)\\?=");

    /** Decodes RFC 2047 "=?UTF-8?B?...?=" words. */
    static String decodeWords(String s) {
        if (s == null || !s.contains("=?")) {
            return s == null ? "" : s;
        }
        // Whitespace between two encoded words is not part of the text.
        s = s.replaceAll("(\\?=)\\s+(=\\?)", "$1$2");
        Matcher m = ENC_WORD.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String decoded;
            try {
                Charset cs = charset(m.group(1));
                byte[] raw;
                if (m.group(2).equalsIgnoreCase("B")) {
                    raw = base64(m.group(3));
                } else {
                    raw = qp(m.group(3).replace('_', ' '), true);
                }
                decoded = new String(raw, cs);
            } catch (RuntimeException e) {
                decoded = m.group(0);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(decoded));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** The display name of a From header, or "me" when it is the account owner. */
    static String sender(String from, String myAddress) {
        String decoded = decodeWords(from).trim();
        String name = decoded;
        String addr = decoded;
        int lt = decoded.lastIndexOf('<');
        int gt = decoded.lastIndexOf('>');
        if (lt >= 0 && gt > lt) {
            addr = decoded.substring(lt + 1, gt).trim();
            name = decoded.substring(0, lt).trim();
        }
        if (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            name = name.substring(1, name.length() - 1).replace("\\\"", "\"").trim();
        }
        if (myAddress != null && addr.equalsIgnoreCase(myAddress.trim())) {
            return "me";
        }
        if (name.isEmpty()) {
            int at = addr.indexOf('@');
            name = at > 0 ? addr.substring(0, at) : addr;
        }
        return name;
    }

    private static final String[] DATE_FORMATS = {
            "EEE, d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm Z", "EEE, d MMM yy HH:mm:ss Z"};

    /** Milliseconds since 1970 for an email Date header, or 0 if it cannot be read. */
    static long date(String header) {
        if (header == null) {
            return 0;
        }
        String s = header.replaceAll("\\(.*?\\)", "").replaceAll("\\s+", " ").trim();
        s = s.replaceAll(" (UT|GMT|UTC)$", " +0000");
        for (String f : DATE_FORMATS) {
            try {
                SimpleDateFormat fmt = new SimpleDateFormat(f, Locale.US);
                fmt.setLenient(true);
                return fmt.parse(s).getTime();
            } catch (Exception ignored) {
                // try the next format
            }
        }
        return 0;
    }

    private static final Pattern URL = Pattern.compile("<?(?:https?://|www\\.)[^\\s<>\"')\\]]+>?",
            Pattern.CASE_INSENSITIVE);

    /** Replaces web addresses with the word "Link" (one "Link" for a run of them). */
    static String maskLinks(String s) {
        if (s == null || s.isEmpty()) {
            return s == null ? "" : s;
        }
        String t = URL.matcher(s).replaceAll("\u0001");
        t = t.replaceAll("\u0001(?:\\s+\u0001)+", "\u0001");
        return t.replace("\u0001", "Link");
    }

    // ---- bodies -----------------------------------------------------------------------------------

    /** A short plain-text preview from a (possibly cut-off) message body. */
    static String preview(Map<String, String> head, byte[] body, int maxChars) {
        try {
            String text = bestText(head.get("content-type"), head.get("content-transfer-encoding"), body, 0);
            if (text == null) {
                return "";
            }
            text = text.replaceAll("[\\s\\u00a0\\u200b-\\u200f\\u034f]+", " ").trim();
            return text.length() > maxChars ? text.substring(0, maxChars) : text;
        } catch (RuntimeException | StackOverflowError e) {
            return "";
        }
    }

    private static String bestText(String contentType, String cte, byte[] body, int depth) {
        String ct = contentType == null ? "text/plain" : contentType;
        String lower = ct.toLowerCase(Locale.US);
        if (lower.startsWith("multipart/") && depth < 4) {
            String boundary = param(ct, "boundary");
            if (boundary == null) {
                return null;
            }
            String plain = null;
            String html = null;
            for (byte[] part : split(body, boundary)) {
                int cut = headerEnd(part);
                String headBlock = new String(part, 0, cut, StandardCharsets.ISO_8859_1);
                Map<String, String> ph = headers(headBlock);
                byte[] pb = java.util.Arrays.copyOfRange(part, Math.min(part.length, cut + 4), part.length);
                if (cut >= part.length) {
                    pb = new byte[0];
                }
                String pct = ph.get("content-type");
                String found = bestText(pct, ph.get("content-transfer-encoding"), pb, depth + 1);
                if (found == null || found.trim().isEmpty()) {
                    continue;
                }
                boolean isHtml = pct != null && pct.toLowerCase(Locale.US).startsWith("text/html");
                if (isHtml) {
                    if (html == null) {
                        html = found;
                    }
                } else if (plain == null) {
                    plain = found;
                }
            }
            return plain != null ? plain : html;
        }
        boolean isHtml = lower.startsWith("text/html");
        if (!lower.startsWith("text/")) {
            return null;
        }
        byte[] raw = transferDecode(cte, body);
        String text = new String(raw, charset(param(ct, "charset")));
        return isHtml ? stripHtml(text) : text;
    }

    private static int headerEnd(byte[] part) {
        for (int i = 0; i + 3 < part.length; i++) {
            if (part[i] == '\r' && part[i + 1] == '\n' && part[i + 2] == '\r' && part[i + 3] == '\n') {
                return i;
            }
        }
        for (int i = 0; i + 1 < part.length; i++) {
            if (part[i] == '\n' && part[i + 1] == '\n') {
                return i;   // bare-LF messages; caller skips 4 bytes, so this is only approximate
            }
        }
        return part.length;
    }

    /** The body parts between boundary lines (the last one may be cut off). */
    private static List<byte[]> split(byte[] body, String boundary) {
        String s = new String(body, StandardCharsets.ISO_8859_1);
        String delim = "--" + boundary;
        List<byte[]> parts = new ArrayList<>();
        int pos = s.indexOf(delim);
        while (pos >= 0) {
            int lineEnd = s.indexOf('\n', pos);
            if (lineEnd < 0) {
                break;
            }
            int next = s.indexOf("\n" + delim, lineEnd);
            String chunk = next < 0 ? s.substring(lineEnd + 1) : s.substring(lineEnd + 1, next);
            if (chunk.endsWith("\r")) {
                chunk = chunk.substring(0, chunk.length() - 1);
            }
            parts.add(chunk.getBytes(StandardCharsets.ISO_8859_1));
            if (next < 0 || s.startsWith(delim + "--", next + 1)) {
                break;
            }
            pos = next + 1;
        }
        return parts;
    }

    private static String param(String header, String name) {
        if (header == null) {
            return null;
        }
        Matcher m = Pattern.compile("(?i)[;\\s]" + name + "\\s*=\\s*(\"([^\"]*)\"|[^;\\s]+)").matcher(header);
        if (m.find()) {
            return m.group(2) != null ? m.group(2) : m.group(1);
        }
        return null;
    }

    private static Charset charset(String name) {
        if (name == null) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(name.trim());
        } catch (RuntimeException e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static byte[] transferDecode(String cte, byte[] body) {
        String e = cte == null ? "" : cte.trim().toLowerCase(Locale.US);
        if (e.equals("base64")) {
            return base64(new String(body, StandardCharsets.ISO_8859_1));
        }
        if (e.equals("quoted-printable")) {
            return qp(new String(body, StandardCharsets.ISO_8859_1), false);
        }
        return body;
    }

    static byte[] base64(String s) {
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '+' || c == '/') {
                clean.append(c);
            }
        }
        while (clean.length() % 4 == 1) {
            clean.setLength(clean.length() - 1);   // cut-off input
        }
        while (clean.length() % 4 != 0) {
            clean.append('=');
        }
        return java.util.Base64.getDecoder().decode(clean.toString());
    }

    static byte[] qp(String s, boolean header) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=' && i + 1 < s.length() && (s.charAt(i + 1) == '\r' || s.charAt(i + 1) == '\n')) {
                i++;
                if (s.charAt(i) == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    i++;
                }
            } else if (c == '=' && i + 2 < s.length() + 0 && hex(s.charAt(i + 1)) >= 0 && hex(s.charAt(i + 2)) >= 0) {
                out.write(hex(s.charAt(i + 1)) * 16 + hex(s.charAt(i + 2)));
                i += 2;
            } else {
                out.write(c & 0xFF);
            }
        }
        return out.toByteArray();
    }

    private static int hex(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        if (c >= 'A' && c <= 'F') {
            return c - 'A' + 10;
        }
        if (c >= 'a' && c <= 'f') {
            return c - 'a' + 10;
        }
        return -1;
    }

    static String stripHtml(String html) {
        StringBuilder out = new StringBuilder(html.length());
        int n = html.length();
        int i = 0;
        while (i < n) {
            char c = html.charAt(i);
            if (c != '<') {
                out.append(c);
                i++;
                continue;
            }
            if (html.startsWith("<!--", i)) {
                int e = html.indexOf("-->", i + 4);
                i = e < 0 ? n : e + 3;
                out.append(' ');
                continue;
            }
            int end = html.indexOf('>', i);
            if (end < 0) {
                break;   // a tag cut off by the end of the fetched text
            }
            int j = i + 1;
            boolean closing = j < end && html.charAt(j) == '/';
            if (closing) {
                j++;
            }
            int k = j;
            while (k < end && Character.isLetterOrDigit(html.charAt(k))) {
                k++;
            }
            String name = html.substring(j, k).toLowerCase(Locale.US);
            if (!closing && (name.equals("style") || name.equals("script") || name.equals("head"))) {
                int close = indexOfIgnoreCase(html, "</" + name, end);
                if (close < 0) {
                    break;   // never closed within the fetched text
                }
                int ce = html.indexOf('>', close);
                i = ce < 0 ? n : ce + 1;
                out.append(' ');
                continue;
            }
            out.append(' ');
            i = end + 1;
        }
        String s = out.toString();
        return s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&zwnj;", " ").replace("&rsquo;", "'");
    }

    private static int indexOfIgnoreCase(String s, String what, int from) {
        int max = s.length() - what.length();
        for (int i = from; i <= max; i++) {
            if (s.regionMatches(true, i, what, 0, what.length())) {
                return i;
            }
        }
        return -1;
    }
}
