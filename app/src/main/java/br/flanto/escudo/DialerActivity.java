package br.flanto.escudo;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.view.Gravity;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Discador simples do Escudo. O Android exige tela de discagem para o app
 * virar telefone padrao. Ligacao de emergencia continua no discador do
 * sistema, por regra do Android.
 */
public class DialerActivity extends Activity {
    private TextView numberView;
    private String number = "";

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(MainActivity.BG);
        getWindow().setNavigationBarColor(MainActivity.BG);
        if (getIntent() != null && getIntent().getData() != null) {
            String s = getIntent().getData().getSchemeSpecificPart();
            if (s != null) number = Uri.decode(s);
        }
        build();
        if (Intent.ACTION_CALL.equals(getIntent() == null ? null : getIntent().getAction())
                && !number.isEmpty()) {
            placeCall();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getData() != null) {
            String s = intent.getData().getSchemeSpecificPart();
            number = s == null ? "" : Uri.decode(s);
            if (numberView != null) numberView.setText(number);
        }
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MainActivity.BG);
        root.setPadding(dp(22), dp(36), dp(22), dp(28));

        TextView title = new TextView(this);
        title.setText("Telefone do Escudo Flanto");
        title.setTextSize(26);
        title.setTextColor(Color.WHITE);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Digite o número e toque em Ligar. Spam recebido é rejeitado antes de tocar.");
        sub.setTextSize(16);
        sub.setTextColor(MainActivity.MUTED);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(8), 0, dp(20));
        root.addView(sub);

        numberView = new TextView(this);
        numberView.setText(number);
        numberView.setTextSize(34);
        numberView.setTextColor(Color.WHITE);
        numberView.setGravity(Gravity.CENTER);
        numberView.setMinHeight(dp(64));
        numberView.setBackground(rounded(MainActivity.SURFACE, 16));
        numberView.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(numberView);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        grid.setPadding(0, dp(18), 0, dp(10));
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
        for (String key : keys) {
            Button b = new Button(this);
            b.setText(key);
            b.setAllCaps(false);
            b.setTextSize(26);
            b.setTextColor(Color.WHITE);
            b.setBackground(rounded(MainActivity.SURFACE2, 16));
            b.setMinHeight(dp(68));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = GridLayout.LayoutParams.WRAP_CONTENT;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(5), dp(5), dp(5), dp(5));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                number += key;
                numberView.setText(number);
            });
            grid.addView(b);
        }
        root.addView(grid);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button erase = actionButton("Apagar", MainActivity.SURFACE2);
        erase.setOnClickListener(v -> {
            if (!number.isEmpty()) number = number.substring(0, number.length() - 1);
            numberView.setText(number);
        });
        Button call = actionButton("Ligar", MainActivity.GREEN);
        call.setOnClickListener(v -> placeCall());
        row.addView(erase);
        row.addView(call);
        root.addView(row);

        Button settings = actionButton("Abrir proteção e diagnóstico", MainActivity.SURFACE2);
        settings.setOnClickListener(v ->
                startActivity(new Intent(this, MainActivity.class)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(14), 0, 0);
        settings.setLayoutParams(lp);
        root.addView(settings);

        setContentView(root);
    }

    private Button actionButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setBackground(rounded(color, 16));
        b.setMinHeight(dp(68));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        b.setLayoutParams(lp);
        return b;
    }

    private void placeCall() {
        String n = number.trim();
        if (n.isEmpty()) {
            Toast.makeText(this, "Digite um número primeiro.", Toast.LENGTH_LONG).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, 7);
            Toast.makeText(this,
                    "Permita ligações e toque em Ligar de novo.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            TelecomManager tm = (TelecomManager) getSystemService(TELECOM_SERVICE);
            Uri uri = Uri.fromParts("tel", n, null);
            if (tm != null) {
                tm.placeCall(uri, new Bundle());
                Intent i = new Intent(this, CallActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(i);
            }
        } catch (Throwable e) {
            Toast.makeText(this,
                    "Não consegui ligar: " + e.getClass().getSimpleName(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
