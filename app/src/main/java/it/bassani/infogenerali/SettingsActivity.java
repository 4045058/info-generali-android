package it.bassani.infogenerali;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Configurazione una tantum: account Gmail mittente, password per le app, destinatario. */
public class SettingsActivity extends Activity {

    static final String PREFS = "cfg", K_USER = "user", K_PASS = "pass", K_TO = "to";
    static final String DEFAULT_USER = "4045058@gmail.com";
    static final String DEFAULT_TO = "4045058+info@gmail.com";
    static final String ARCHIVE_URL = "https://claude.ai/artifact/TZAdRxuPDKqpZ7P5TSdeEn";

    private EditText user, pass, to;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Info generali – impostazioni");
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        col.setPadding(pad, pad, pad, pad);

        Button open = new Button(this);
        open.setText("Apri archivio Info generali");
        open.setOnClickListener(v -> {
            try {
                startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(ARCHIVE_URL)));
            } catch (Exception e) {
                Toast.makeText(this, "Impossibile aprire il link", Toast.LENGTH_LONG).show();
            }
        });
        col.addView(open);
        col.addView(label(" "));

        col.addView(label("Questa app aggiunge l'icona \"Info generali\" al menu Condividi. "
                + "Toccandola, il contenuto (link, testo, foto, PDF) viene inviato subito per email "
                + "all'archivio Info generali, senza altre operazioni.\n"));
        col.addView(label("Account Gmail da cui inviare"));
        user = field(p.getString(K_USER, DEFAULT_USER), InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        col.addView(user);
        col.addView(label("\nPassword per le app di Google (16 lettere)"));
        pass = field(p.getString(K_PASS, ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(pass);
        col.addView(label("Si crea su myaccount.google.com → Sicurezza → Verifica in due passaggi → "
                + "Password per le app. Non è la password normale di Gmail.\n"));
        col.addView(label("Destinatario"));
        to = field(p.getString(K_TO, DEFAULT_TO), InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        col.addView(to);

        Button save = new Button(this);
        save.setText("Salva");
        save.setOnClickListener(v -> { store(); Toast.makeText(this, "Salvato", Toast.LENGTH_SHORT).show(); });
        col.addView(save);

        Button test = new Button(this);
        test.setText("Invia email di prova");
        test.setOnClickListener(v -> sendTest());
        col.addView(test);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
    }

    private void store() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(K_USER, user.getText().toString().trim())
                .putString(K_PASS, pass.getText().toString().trim())
                .putString(K_TO, to.getText().toString().trim())
                .apply();
    }

    private void sendTest() {
        store();
        final String u = user.getText().toString().trim(), pw = pass.getText().toString().trim(), t = to.getText().toString().trim();
        Toast.makeText(this, "Invio prova…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String msg;
            try {
                Smtp.send(u, pw, t, "Info – prova app Android", "Email di prova dall'app Info generali.", new ArrayList<>());
                msg = "Prova inviata ✓ Controlla la casella.";
            } catch (Exception e) {
                msg = "Errore: " + e.getMessage();
            }
            final String m = msg;
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }

    private TextView label(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(16);
        return tv;
    }

    private EditText field(String value, int type) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setInputType(type == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                ? InputType.TYPE_CLASS_TEXT | type : type);
        e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }
}
