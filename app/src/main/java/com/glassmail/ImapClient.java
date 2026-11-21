package com.glassmail;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A very small read-only IMAP client, just enough to list the newest messages of a Gmail inbox. */
final class ImapClient implements Closeable {

    /** What went wrong, in words the person can act on. */
    static final class ImapException extends IOException {
        ImapException(String message) {
            super(message);
        }
    }

    static final class Mail {
        long uid;
        String from = "";
        String subject = "";
        String preview = "";
        long date;
        boolean unread;
        boolean attachment;
        String thread = "";   // Gmail conversation id, in hex (what Gmail's web addresses use)
    }

    private static final class Untagged {
        final StringBuilder meta = new StringBuilder();
        final List<String> labels = new ArrayList<>();
        final List<byte[]> literals = new ArrayList<>();
    }

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private int tagCounter;
    private List<Untagged> lastUntagged = new ArrayList<>();

    ImapClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new java.io.BufferedInputStream(socket.getInputStream());
        this.out = socket.getOutputStream();
        readLogicalLine();   // greeting
    }

    static ImapClient connect(String host, int port) throws IOException {
        javax.net.ssl.SSLSocket s = (javax.net.ssl.SSLSocket)
                javax.net.ssl.SSLSocketFactory.getDefault().createSocket();
        s.connect(new java.net.InetSocketAddress(host, port), 15000);
        s.setSoTimeout(25000);
        s.startHandshake();
        return new ImapClient(s);
    }

    @Override
    public void close() {
        try {
            command("LOGOUT");
        } catch (IOException ignored) {
            // closing anyway
        }
        try {
            socket.close();
        } catch (IOException ignored) {
            // closing anyway
        }
    }

    // ---- protocol plumbing -----------------------------------------------------------------------

    private String readLine() throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') {
                break;
            }
            if (c != '\r') {
                buf.write(c);
            }
        }
        if (c < 0 && buf.size() == 0) {
            throw new ImapException("The connection to Gmail was closed.");
        }
        return new String(buf.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static final Pattern LITERAL = Pattern.compile("\\{(\\d+)\\}$");

    /** One response line, with any {n} literals pulled out of it. */
    private Untagged readLogicalLine() throws IOException {
        Untagged u = new Untagged();
        while (true) {
            String line = readLine();
            Matcher m = LITERAL.matcher(line);
            if (!m.find()) {
                u.meta.append(line);
                return u;
            }
            String before = line.substring(0, m.start());
            u.meta.append(before).append(" <literal> ");
            u.labels.add(before);
            int n = Integer.parseInt(m.group(1));
            byte[] data = new byte[n];
            int got = 0;
            while (got < n) {
                int r = in.read(data, got, n - got);
                if (r < 0) {
                    throw new ImapException("The connection to Gmail was closed.");
                }
                got += r;
            }
            u.literals.add(data);
        }
    }

    /** Sends a command and returns the status line text; the untagged replies go in lastUntagged. */
    private String command(String cmd) throws IOException {
        String tag = "A" + (++tagCounter);
        out.write((tag + " " + cmd + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
        lastUntagged = new ArrayList<>();
        while (true) {
            Untagged u = readLogicalLine();
            String text = u.meta.toString();
            if (text.startsWith(tag + " ")) {
                String rest = text.substring(tag.length() + 1);
                if (!rest.toUpperCase(Locale.US).startsWith("OK")) {
                    throw new ImapException(friendly(rest));
                }
                return rest;
            }
            lastUntagged.add(u);
        }
    }

    private static String friendly(String status) {
        String s = status.toUpperCase(Locale.US);
        if (s.contains("AUTHENTICATIONFAILED") || s.contains("INVALID CREDENTIALS") || s.contains("AUTHENTICATE")) {
            return "Gmail refused the sign-in. Check the address and the app password (not your normal password).";
        }
        if (s.contains("WEB LOGIN REQUIRED") || s.contains("ALERT")) {
            return "Gmail wants you to approve this sign-in. Check your email for a security alert, then try again.";
        }
        return "Gmail said: " + status.trim();
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    // ---- mail ------------------------------------------------------------------------------------

    void login(String user, String password) throws IOException {
        command("LOGIN " + quote(user) + " " + quote(password));
    }

    /**
     * Newest messages first. {@code query} is an IMAP search such as "ALL", "UNSEEN" or
     * "X-GM-RAW \"category:primary\"".
     */
    List<Mail> newest(String query, int count, String myAddress, int previewChars) throws IOException {
        command("EXAMINE INBOX");
        List<Long> uids = search(query);
        if (uids.isEmpty()) {
            return new ArrayList<>();
        }
        Collections.sort(uids, Collections.reverseOrder());
        if (uids.size() > count) {
            uids = new ArrayList<>(uids.subList(0, count));
        }
        Set<Long> withAttachment = new HashSet<>();
        try {
            withAttachment.addAll(search("X-GM-RAW \"has:attachment\""));
        } catch (ImapException ignored) {
            // not Gmail, or search unsupported: just show no paperclips
        }
        StringBuilder set = new StringBuilder();
        for (Long u : uids) {
            if (set.length() > 0) {
                set.append(',');
            }
            set.append(u);
        }
        command("UID FETCH " + set + " (UID FLAGS X-GM-THRID BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE "
                + "CONTENT-TYPE CONTENT-TRANSFER-ENCODING)] BODY.PEEK[TEXT]<0.6000>)");
        List<Mail> mails = new ArrayList<>();
        for (Untagged u : lastUntagged) {
            Mail mail = parseFetch(u, myAddress, previewChars);
            if (mail != null) {
                mail.attachment = withAttachment.contains(mail.uid);
                mails.add(mail);
            }
        }
        Collections.sort(mails, (a, b) -> Long.compare(b.uid, a.uid));
        return mails;
    }

    private List<Long> search(String query) throws IOException {
        command("UID SEARCH " + query);
        List<Long> ids = new ArrayList<>();
        for (Untagged u : lastUntagged) {
            String t = u.meta.toString();
            if (t.toUpperCase(Locale.US).startsWith("* SEARCH")) {
                for (String part : t.substring(8).trim().split("\\s+")) {
                    if (!part.isEmpty()) {
                        try {
                            ids.add(Long.parseLong(part));
                        } catch (NumberFormatException ignored) {
                            // skip
                        }
                    }
                }
            }
        }
        return ids;
    }

    private static final Pattern UID = Pattern.compile("\\bUID (\\d+)");
    private static final Pattern THREAD = Pattern.compile("\\bX-GM-THRID (\\d+)");
    private static final Pattern FLAGS = Pattern.compile("\\bFLAGS \\(([^)]*)\\)");

    private static Mail parseFetch(Untagged u, String myAddress, int previewChars) {
        String meta = u.meta.toString();
        if (!meta.contains("FETCH")) {
            return null;
        }
        Matcher um = UID.matcher(meta);
        if (!um.find()) {
            return null;
        }
        Mail mail = new Mail();
        mail.uid = Long.parseLong(um.group(1));
        Matcher tm = THREAD.matcher(meta);
        if (tm.find()) {
            mail.thread = new java.math.BigInteger(tm.group(1)).toString(16);
        }
        Matcher fm = FLAGS.matcher(meta);
        mail.unread = !(fm.find() && fm.group(1).contains("\\Seen"));
        Map<String, String> head = new java.util.HashMap<>();
        byte[] body = new byte[0];
        for (int i = 0; i < u.literals.size() && i < u.labels.size(); i++) {
            String label = u.labels.get(i).toUpperCase(Locale.US);
            if (label.contains("BODY[TEXT")) {
                body = u.literals.get(i);
            } else if (label.contains("HEADER")) {
                head = MailParser.headers(new String(u.literals.get(i), StandardCharsets.ISO_8859_1));
            }
        }
        mail.from = MailParser.sender(headerText(head.get("from")), myAddress);
        mail.subject = MailParser.maskLinks(MailParser.decodeWords(headerText(head.get("subject"))).trim());
        mail.date = MailParser.date(head.get("date"));
        mail.preview = MailParser.maskLinks(MailParser.preview(head, body, previewChars * 2));
        if (mail.preview.length() > previewChars) {
            mail.preview = mail.preview.substring(0, previewChars);
        }
        return mail;
    }

    /** Header bytes were read as Latin-1; undo that when the header holds raw UTF-8. */
    private static String headerText(String s) {
        if (s == null) {
            return "";
        }
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) {
                return new String(s.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
            }
        }
        return s;
    }
}
