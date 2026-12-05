package it.bassani.infogenerali;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Invio minimo via SMTP Gmail (smtp.gmail.com:465, SSL) con password per le app. */
final class Smtp {

    static final class Attachment {
        final String name, mime;
        final byte[] data;
        Attachment(String name, String mime, byte[] data) { this.name = name; this.mime = mime; this.data = data; }
    }

    private BufferedReader in;
    private OutputStream out;

    static void send(String user, String appPassword, String to, String subject, String body,
                     List<Attachment> attachments) throws IOException {
        new Smtp().run(user, appPassword.replace(" ", ""), to, subject, body, attachments);
    }

    private void run(String user, String pass, String to, String subject, String body,
                     List<Attachment> atts) throws IOException {
        SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket("smtp.gmail.com", 465);
        s.setSoTimeout(60000);
        try {
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            out = s.getOutputStream();
            expect(220);
            cmd("EHLO infogenerali.app", 250);
            cmd("AUTH LOGIN", 334);
            cmd(b64(user), 334);
            try {
                cmd(b64(pass), 235);
            } catch (IOException e) {
                String r = String.valueOf(e.getMessage());
                if (r.contains("534")) throw new IOException("Gmail vuole una PASSWORD PER LE APP (16 lettere), non la password normale.");
                if (r.contains("535")) throw new IOException("Password per le app non accettata: generane una nuova e incollala (" + user + ").");
                throw new IOException("Accesso Gmail rifiutato: " + r);
            }
            cmd("MAIL FROM:<" + user + ">", 250);
            cmd("RCPT TO:<" + to + ">", 250);
            cmd("DATA", 354);
            write(buildMime(user, to, subject, body, atts));
            cmd("\r\n.", 250);
            cmd("QUIT", 221);
        } finally {
            try { s.close(); } catch (IOException ignored) { }
        }
    }

    private String buildMime(String from, String to, String subject, String body, List<Attachment> atts) {
        String boundary = "=_IG_" + UUID.randomUUID();
        StringBuilder m = new StringBuilder();
        m.append("From: ").append(from).append("\r\n");
        m.append("To: ").append(to).append("\r\n");
        m.append("Subject: =?UTF-8?B?").append(b64(subject)).append("?=\r\n");
        m.append("Date: ").append(new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(new Date())).append("\r\n");
        m.append("MIME-Version: 1.0\r\n");
        m.append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append("\"\r\n\r\n");
        m.append("--").append(boundary).append("\r\n");
        m.append("Content-Type: text/plain; charset=UTF-8\r\n");
        m.append("Content-Transfer-Encoding: base64\r\n\r\n");
        m.append(wrap(Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)))).append("\r\n");
        for (Attachment a : atts) {
            String n = a.name.replace("\"", "");
            m.append("--").append(boundary).append("\r\n");
            m.append("Content-Type: ").append(a.mime).append("; name=\"").append(n).append("\"\r\n");
            m.append("Content-Disposition: attachment; filename=\"").append(n).append("\"\r\n");
            m.append("Content-Transfer-Encoding: base64\r\n\r\n");
            m.append(wrap(Base64.getEncoder().encodeToString(a.data))).append("\r\n");
        }
        m.append("--").append(boundary).append("--");
        return m.toString();
    }

    private static String wrap(String s) {
        StringBuilder b = new StringBuilder(s.length() + s.length() / 76 * 2);
        for (int i = 0; i < s.length(); i += 76) {
            b.append(s, i, Math.min(s.length(), i + 76)).append("\r\n");
        }
        return b.toString();
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private void write(String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private void cmd(String line, int code) throws IOException {
        write(line + "\r\n");
        expect(code);
    }

    private void expect(int code) throws IOException {
        String line;
        do {
            line = in.readLine();
            if (line == null) throw new IOException("Connessione chiusa dal server");
        } while (line.length() > 3 && line.charAt(3) == '-');
        if (!line.startsWith(String.valueOf(code))) throw new IOException("Risposta Gmail: " + line);
    }
}
