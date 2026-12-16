package br.flanto.escudo;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.Call;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Tela de chamada do Escudo: so aparece para quem pode tocar. */
public class CallActivity extends Activity {
    private TextView nameView;
    private TextView stateView;
    private Button answerBtn;
    private Button speakerBtn;
    private Button muteBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int emptyTicks = 0;

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private Button bigBtn(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(20);
        b.setTextColor(Color.WHITE);
        b.setTypeface(b.getTypeface(), android.graphics.Typeface.BOLD);
        b.setBackground(rounded(color, 18));
        b.setMinHeight(dp(72));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        b.setLayoutParams(lp);
        return b;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(MainActivity.BG);
        getWindow().setNavigationBarColor(MainActivity.BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MainActivity.BG);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(48), dp(24), dp(36));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(110), dp(110));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logo.setLayoutParams(logoLp);
        root.addView(logo);

        nameView = new TextView(this);
        nameView.setTextSize(32);
        nameView.setTextColor(Color.WHITE);
        nameView.setTypeface(nameView.getTypeface(), android.graphics.Typeface.BOLD);
        nameView.setGravity(Gravity.CENTER);
        nameView.setPadding(0, dp(20), 0, dp(6));
        root.addView(nameView);

        stateView = new TextView(this);
        stateView.setTextSize(19);
        stateView.setTextColor(MainActivity.MUTED);
        stateView.setGravity(Gravity.CENTER);
        stateView.setPadding(0, 0, 0, dp(28));
        root.addView(stateView);

        answerBtn = bigBtn("Atender", MainActivity.GREEN);
        answerBtn.setOnClickListener(v -> {
            EscudoInCallService.answerCurrent();
            refresh();
        });
        root.addView(answerBtn);

        Button endBtn = bigBtn("Recusar / Encerrar", MainActivity.RED);
        endBtn.setOnClickListener(v -> {
            EscudoInCallService.declineCurrent();
            finish();
        });
        root.addView(endBtn);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        speakerBtn = bigBtn("Viva-voz", MainActivity.SURFACE2);
        speakerBtn.setTextSize(17);
        speakerBtn.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        speakerBtn.setOnClickListener(v -> {
            boolean on = EscudoInCallService.toggleSpeaker();
            speakerBtn.setText(on ? "Viva-voz ligado" : "Viva-voz");
        });
        muteBtn = bigBtn("Mudo", MainActivity.SURFACE2);
        muteBtn.setTextSize(17);
        LinearLayout.LayoutParams muteLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        muteLp.setMargins(dp(12), dp(8), 0, dp(8));
        muteBtn.setLayoutParams(muteLp);
        muteBtn.setOnClickListener(v -> {
            boolean on = EscudoInCallService.toggleMute();
            muteBtn.setText(on ? "Mudo ligado" : "Mudo");
        });
        row.addView(speakerBtn);
        row.addView(muteBtn);
        root.addView(row);

        TextView hint = new TextView(this);
        hint.setText("Quem pode tocar passa pelo Escudo. Spam é rejeitado antes desta tela.");
        hint.setTextSize(15);
        hint.setTextColor(MainActivity.MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(24), 0, 0);
        root.addView(hint);

        setContentView(root);
        refresh();
    }

    private String stateLabel(int state) {
        switch (state) {
            case Call.STATE_RINGING: return "Chamada recebida";
            case Call.STATE_DIALING: return "Ligando";
            case Call.STATE_CONNECTING: return "Conectando";
            case Call.STATE_ACTIVE: return "Em chamada";
            case Call.STATE_HOLDING: return "Em espera";
            case Call.STATE_DISCONNECTING: return "Encerrando";
            case Call.STATE_DISCONNECTED: return "Chamada encerrada";
            default: return "Chamada";
        }
    }

    private void refresh() {
        Call call = EscudoInCallService.currentCall();
        String name = EscudoInCallService.currentName();
        String number = EscudoInCallService.currentNumber();
        nameView.setText(!name.isEmpty() ? name
                : number.isEmpty() ? "Número oculto" : number);
        if (call == null) {
            stateView.setText("Chamada encerrada");
            answerBtn.setEnabled(false);
            emptyTicks++;
            if (emptyTicks >= 3) finish();
            return;
        }
        emptyTicks = 0;
        int state = call.getState();
        stateView.setText(stateLabel(state)
                + (!name.isEmpty() && !number.isEmpty() ? "\n" + number : ""));
        answerBtn.setEnabled(state == Call.STATE_RINGING);
        answerBtn.setText(state == Call.STATE_RINGING ? "Atender" : "Em chamada");
        if (state == Call.STATE_DISCONNECTED) finish();
    }

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 600);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }
}
