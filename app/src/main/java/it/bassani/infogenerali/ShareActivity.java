package it.bassani.infogenerali;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Riceve il contenuto dal menu Condividi e lo invia subito all'indirizzo Info generali. */
public class ShareActivity extends Activity {

    private static final long MAX_BYTES = 20L * 1024 * 1024; // limite Gmail ~25 MB

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences p = getSharedPreferences(SettingsActivity.PREFS, MODE_PRIVATE);
        String user = p.getString(SettingsActivity.K_USER, "");
        String pass = p.getString(SettingsActivity.K_PASS, "");
        String to = p.getString(SettingsActivity.K_TO, SettingsActivity.DEFAULT_TO);

        if (user.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Configura prima l'app Info generali", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            finish();
            return;
        }

        final Intent intent = getIntent();
        final Context app = getApplicationContext();

        // Piccola finestra con la nota facoltativa, poi invio
        final EditText note = new EditText(this);
        note.setHint("Nota facoltativa: paese, prodotto, ente, commento…");
        note.setMinLines(2);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(note);
        String preview = str(intent.getStringExtra(Intent.EXTRA_TEXT));
        if (preview.isEmpty()) preview = "(file allegato)";
        if (preview.length() > 120) preview = preview.substring(0, 120) + "…";
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("Invia a Info generali")
                .setMessage(preview)
                .setView(box)
                .setPositiveButton("Invia", (d, w) -> send(app, intent, user, pass, to, note.getText().toString().trim()))
                .setNegativeButton("Annulla", (d, w) -> finish())
                .setOnCancelListener(d -> finish())
                .show();
        note.requestFocus();
    }

    private void send(Context app, Intent intent, String user, String pass, String to, String nota) {
        Toast.makeText(app, "Invio a Info generali…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String msg;
            try {
                String text = str(intent.getStringExtra(Intent.EXTRA_TEXT));
                String sub = str(intent.getStringExtra(Intent.EXTRA_SUBJECT));
                List<Smtp.Attachment> atts = readAttachments(app, intent);
                runOnUiThread(this::finish); // file letti: si torna all'app di partenza
                String stamp = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALY).format(new Date());
                String subject = "Info" + (sub.isEmpty() ? "" : " – " + sub);
                if (sub.isEmpty() && !text.isEmpty()) {
                    String first = text.split("\n")[0].trim();
                    subject = "Info – " + (first.length() > 70 ? first.substring(0, 70) + "…" : first);
                }
                if (!nota.isEmpty()) {
                    subject = "Info – " + (nota.length() > 70 ? nota.substring(0, 70) + "…" : nota);
                }
                String body = (nota.isEmpty() ? "" : "Nota di Carlo: " + nota + "\n\n")
                        + (text.isEmpty() ? "(contenuto in allegato)" : text)
                        + "\n\n— Inviato da Info generali (Android), " + stamp;
                Smtp.send(user, pass, to, subject, body, atts);
                msg = "Inviato a Info generali ✓" + (atts.isEmpty() ? "" : " (" + atts.size() + " allegati)");
            } catch (Exception e) {
                msg = "Invio non riuscito: " + e.getMessage();
            }
            final String m = msg;
            new Handler(Looper.getMainLooper()).post(() -> {
                Toast.makeText(app, m, Toast.LENGTH_LONG).show();
                if (!isFinishing()) finish();
            });
        }).start();
    }

    private static String str(String s) { return s == null ? "" : s.trim(); }

    private static List<Smtp.Attachment> readAttachments(Context c, Intent i) throws Exception {
        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            ArrayList<Uri> list = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        } else {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        }
        List<Smtp.Attachment> out = new ArrayList<>();
        long total = 0;
        ContentResolver cr = c.getContentResolver();
        int n = 1;
        for (Uri u : uris) {
            String mime = cr.getType(u);
            if (mime == null) mime = i.getType() != null && !i.getType().endsWith("*") ? i.getType() : "application/octet-stream";
            String name = displayName(cr, u);
            if (name == null) name = "allegato" + n + extFor(mime);
            byte[] data = readAll(cr, u, MAX_BYTES - total);
            total += data.length;
            out.add(new Smtp.Attachment(name, mime, data));
            n++;
        }
        return out;
    }

    private static String displayName(ContentResolver cr, Uri u) {
        try (Cursor cur = cr.query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (Exception ignored) { }
        return null;
    }

    private static String extFor(String mime) {
        if (mime.contains("jpeg")) return ".jpg";
        if (mime.contains("png")) return ".png";
        if (mime.contains("pdf")) return ".pdf";
        if (mime.startsWith("video/")) return ".mp4";
        return "";
    }

    private static byte[] readAll(ContentResolver cr, Uri u, long limit) throws Exception {
        try (InputStream is = cr.openInputStream(u)) {
            if (is == null) throw new Exception("file non leggibile");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            long tot = 0;
            while ((r = is.read(buf)) > 0) {
                tot += r;
                if (tot > limit) throw new Exception("allegati oltre 20 MB");
                bo.write(buf, 0, r);
            }
            return bo.toByteArray();
        }
    }
}
