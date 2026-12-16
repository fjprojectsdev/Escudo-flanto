package br.flanto.escudo;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.role.RoleManager;
import android.app.usage.UsageStatsManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.UserManager;
import android.provider.CallLog;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Escudo Flanto 3.0. Design system unico aplicado em todas as telas:
 * fundo quase preto azulado, surface cinza azulado escuro, primary ciano,
 * gradiente azul roxo rosa so no botao principal, item ativo da navegacao
 * e banner do topo. Verde so para status, vermelho so para remocao e erro.
 * Tipografia: titulo 22, secao 16, corpo 15, apoio 13, metrica 26.
 * Componentes unicos: card, botao primario, secundario, perigo, pequeno,
 * input, item de lista e toggle.
 */
public class MainActivity extends Activity {
    private Store store;
    private Rules.Config cfg;
    private LinearLayout root;
    private int tab = 0; // 0 Inicio, 1 Bloqueios, 2 Regras, 3 Ajustes
    private boolean showTechDetails = false;
    private int filterPeriod = 0; // 0 tudo, 1 hoje, 2 sete dias
    private int filterAction = 0; // 0 todas, 1 bloqueadas, 2 liberadas
    private boolean role, dialerRole, notifAccess, permsOk, contactsPerm;
    private boolean bgRestricted, batteryOk, totalActive;

    // ---- Design system ----
    static final int BG = Color.parseColor("#090B14");            // quase preto azulado
    static final int SURFACE = Color.parseColor("#131625");      // card
    static final int SURFACE2 = Color.parseColor("#1A1E30");     // card elevado / input
    static final int BORDER = Color.parseColor("#252A3D");       // borda discreta
    static final int TEXT = Color.parseColor("#F8FAFC");
    static final int MUTED = Color.parseColor("#94A3B8");     // texto de apoio
    static final int CYAN = Color.parseColor("#22D3EE");       // primary
    static final int GREEN = Color.parseColor("#22C55E");      // success, so status
    static final int RED = Color.parseColor("#EF4444");       // danger, so remocao/erro
    static final int AMBER = Color.parseColor("#F59E0B");      // aviso
    static final int RADIUS = 16;

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    /** Gradiente da marca. Uso restrito: botao principal, nav ativa, banner. */
    private GradientDrawable gradient(float radiusDp) {
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.rgb(14, 165, 233), Color.rgb(124, 58, 237),
                        Color.rgb(219, 39, 119)});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    // ---- Tipografia ----
    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setLineSpacing(dp(2), 1.1f);
        return t;
    }
    private TextView title(String s) { return text(s, 22, TEXT, true); }
    private TextView sectionTitle(String s) {
        TextView t = text(s, 16, TEXT, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(2), dp(22), dp(2), dp(8));
        t.setLayoutParams(lp);
        return t;
    }
    private TextView body(String s) { return text(s, 15, TEXT, false); }
    private TextView support(String s) { return text(s, 13, MUTED, false); }

    // ---- Componentes ----
    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(SURFACE, BORDER, RADIUS));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        c.setLayoutParams(lp);
        return c;
    }

    private Button baseButton(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setSingleLine(true);
        b.setOnClickListener(l);
        b.setStateListAnimator(null);
        return b;
    }

    /** Botao primario: unico com gradiente, um por tela. */
    private Button primaryButton(String s, View.OnClickListener l) {
        Button b = baseButton(s, l);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(gradient(RADIUS));
        b.setMinHeight(dp(54));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(8), 0, dp(8));
        b.setLayoutParams(lp);
        return b;
    }

    /** Botao secundario: fundo escuro com borda discreta. */
    private Button secondaryButton(String s, View.OnClickListener l) {
        Button b = baseButton(s, l);
        b.setTextSize(15);
        b.setTextColor(TEXT);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(rounded(SURFACE2, BORDER, RADIUS));
        b.setMinHeight(dp(50));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), dp(6), dp(4), dp(6));
        b.setLayoutParams(lp);
        return b;
    }

    /** Botao secundario de largura total, para listas de acoes. */
    private Button secondaryFull(String s, View.OnClickListener l) {
        Button b = secondaryButton(s, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(5), 0, dp(5));
        b.setLayoutParams(lp);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        return b;
    }

    /** Acao pequena: texto discreto, para copiar, denunciar, liberar. */
    private Button smallButton(String s, int color, View.OnClickListener l) {
        Button b = baseButton(s, l);
        b.setTextSize(14);
        b.setTextColor(color);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(rounded(Color.TRANSPARENT, BORDER, 12));
        b.setMinHeight(dp(44));
        b.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), dp(4), dp(3), dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    private void styleInput(EditText e) {
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(16);
        e.setBackground(rounded(SURFACE2, BORDER, 12));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        e.setMinHeight(dp(52));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        e.setLayoutParams(lp);
    }

    private void styleToggle(android.widget.CompoundButton b) {
        b.setTextColor(TEXT);
        b.setButtonTintList(ColorStateList.valueOf(CYAN));
        b.setMinHeight(dp(52));
    }

    /** Toggle padrao: titulo, descricao curta e switch alinhado. */
    private LinearLayout toggleRow(String title, String desc, boolean checked,
            android.widget.CompoundButton.OnCheckedChangeListener l) {
        LinearLayout row = card();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.setPadding(0, 0, dp(12), 0);
        texts.addView(text(title, 15, TEXT, true));
        if (desc != null && !desc.isEmpty()) {
            TextView d = support(desc);
            d.setPadding(0, dp(3), 0, 0);
            texts.addView(d);
        }
        row.addView(texts);
        Switch s = new Switch(this);
        s.setChecked(checked);
        s.setMinHeight(dp(48));
        s.setMinWidth(dp(56));
        s.setOnCheckedChangeListener(l);
        styleToggle(s);
        row.addView(s);
        return row;
    }

    /** Linha de status: check ou aviso, rotulo e valor curto. */
    private LinearLayout statusRow(String name, String value, boolean ok) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        TextView icon = text(ok ? "✓" : "!", 15, ok ? GREEN : AMBER, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(SURFACE2, 0, 999));
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(28), dp(28)));
        row.addView(icon);
        TextView n = body(name);
        n.setPadding(dp(12), 0, 0, 0);
        n.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(n);
        row.addView(text(value, 14, ok ? GREEN : AMBER, true));
        return row;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(dp(40), 0, 0, 0);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout emptyState(String title, String desc) {
        LinearLayout c = card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(22), dp(20), dp(22));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setAlpha(0.55f);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        c.addView(logo);
        TextView t = text(title, 16, TEXT, true);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(0, dp(12), 0, dp(4));
        c.addView(t);
        TextView d = support(desc);
        d.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(d);
        return c;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        store = new Store(this);
        store.unifyStatsOnce();
        // 3.1: abrir o app varre notificacao de perdida de spam que
        // escapou, e pede reconexao do ouvinte se ele estiver morto.
        EscudoNotificationListener.sweepOnAppOpen(this);
        cfg = store.config();
        requestMissingPermissions();
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        EscudoNotificationListener.sweepOnAppOpen(this);
        if (root != null) build();
    }

    // ---- Estado do sistema ----
    private boolean hasRole() {
        RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
        return rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }
    private boolean hasDialerRole() {
        RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
        return rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
    }
    private void requestDialerRole() {
        RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), 3);
        } else toast("Este celular não oferece trocar o app de telefone padrão.");
    }
    private boolean notificationAccess() {
        try {
            String enabled = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return enabled != null && enabled.contains(getPackageName());
        } catch (Throwable e) { return false; }
    }
    private void openNotificationAccess() {
        openIntent(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                "Abra Configurações, Notificações, Acesso a notificações e ligue o Escudo Flanto.");
    }
    private boolean perm(String name) {
        return checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
    }
    private String[] wantedPermissions() {
        List<String> list = new ArrayList<>();
        list.add(Manifest.permission.READ_CONTACTS);
        list.add(Manifest.permission.READ_PHONE_STATE);
        list.add(Manifest.permission.CALL_PHONE);
        list.add(Manifest.permission.ANSWER_PHONE_CALLS);
        list.add(Manifest.permission.READ_CALL_LOG);
        list.add(Manifest.permission.WRITE_CALL_LOG);
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS);
        return list.toArray(new String[0]);
    }
    private boolean allPermissions() {
        for (String name : wantedPermissions()) if (!perm(name)) return false;
        return true;
    }
    private void requestMissingPermissions() {
        List<String> missing = new ArrayList<>();
        for (String name : wantedPermissions()) if (!perm(name)) missing.add(name);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 1);
    }
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 3) {
            toast(hasDialerRole()
                    ? "Telefone padrão ativo. O Escudo manda na tela de chamada."
                    : "Telefone padrão continua com outro app. Toque no passo 1 e confirme o Escudo.");
            build();
        }
        if (requestCode == 2) {
            toast(hasRole()
                    ? "Papel de triagem ativo. O Escudo está bloqueando."
                    : "Papel de triagem continua inativo. Toque no botão de ativar e confirme.");
            build();
        }
    }
    private void requestRole() {
        RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            startActivityForResult(
                    rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 2);
        } else toast("Este celular não oferece o papel de identificador de chamadas.");
    }
    private boolean roleAvailable() {
        RoleManager rm = (RoleManager) getSystemService(Context.ROLE_SERVICE);
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING);
    }
    private boolean batteryUnrestricted() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }
    private boolean backgroundRestricted() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        return am != null && am.isBackgroundRestricted();
    }
    private String standbyLabel() {
        try {
            UsageStatsManager usm = (UsageStatsManager)
                    getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return "desconhecido";
            int b = usm.getAppStandbyBucket();
            if (b <= UsageStatsManager.STANDBY_BUCKET_ACTIVE) return "ativo (" + b + ")";
            if (b <= UsageStatsManager.STANDBY_BUCKET_WORKING_SET) return "uso frequente (" + b + ")";
            if (b <= UsageStatsManager.STANDBY_BUCKET_FREQUENT) return "frequente (" + b + ")";
            if (b <= UsageStatsManager.STANDBY_BUCKET_RARE) return "raro (" + b + ")";
            return "restrito (" + b + "), o Android pode não chamar o Escudo";
        } catch (Throwable e) { return "desconhecido"; }
    }
    private String defaultDialer() {
        try {
            TelecomManager tm = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
            String p = tm == null ? null : tm.getDefaultDialerPackage();
            return p == null ? "nenhum informado" : p;
        } catch (Throwable e) { return "desconhecido"; }
    }
    private boolean serviceDeclared() {
        try {
            Intent i = new Intent("android.telecom.CallScreeningService");
            i.setPackage(getPackageName());
            List<ResolveInfo> list = getPackageManager()
                    .queryIntentServices(i, PackageManager.MATCH_ALL);
            return list != null && !list.isEmpty();
        } catch (Throwable e) { return false; }
    }
    private boolean userUnlocked() {
        UserManager um = (UserManager) getSystemService(Context.USER_SERVICE);
        return um == null || um.isUserUnlocked();
    }
    private void openIntent(Intent i, String failMsg) {
        try { startActivity(i); } catch (Throwable e) { toast(failMsg); }
    }
    private void requestBatteryUnrestricted() {
        openIntent(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:" + getPackageName())),
                "Abra Configurações, Apps, Escudo Flanto, Bateria e escolha Sem restrição.");
    }
    private void activateTotalProtection() {
        cfg.enabled = true;
        cfg.totalProtection = true;
        cfg.rejectUnknown = true;
        cfg.recadosEnabled = false;
        store.saveConfig(cfg);
        if (!allPermissions()) {
            toast("Permita contatos, telefone, registro de chamadas e notificações.");
            requestMissingPermissions();
        } else if (!hasDialerRole()) {
            toast("Passo 1: confirme o Escudo como app de telefone padrão.");
            requestDialerRole();
        } else if (!hasRole()) {
            toast("Passo 2: confirme o Escudo como identificador de chamadas e spam.");
            requestRole();
        } else if (!notificationAccess()) {
            toast("Passo 3: ligue o acesso a notificações do Escudo para apagar alerta de spam.");
            openNotificationAccess();
        } else if (!batteryUnrestricted()) {
            toast("Passo 4: libere a bateria sem restrição.");
            requestBatteryUnrestricted();
        } else {
            toast("Proteção máxima ativa. Só contato salvo, lista branca e emergência tocam.");
        }
        build();
    }
    private void computeState() {
        role = hasRole();
        dialerRole = hasDialerRole();
        notifAccess = notificationAccess();
        permsOk = allPermissions();
        contactsPerm = perm(Manifest.permission.READ_CONTACTS);
        bgRestricted = backgroundRestricted();
        batteryOk = batteryUnrestricted();
        totalActive = role && dialerRole && notifAccess && permsOk
                && cfg.enabled && cfg.totalProtection
                && contactsPerm && !bgRestricted && batteryOk;
    }
    private void confirm(String title, String message, Runnable action) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(title).setMessage(message)
                .setPositiveButton("Confirmar", (d, w) -> action.run())
                .setNegativeButton("Cancelar", (d, w) -> build())
                .show();
    }

    // ---- Estrutura: barra superior, conteudo, navegacao inferior ----
    private void build() {
        cfg = store.config();
        computeState();
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(20), dp(14), dp(20), dp(10));
        ImageView topLogo = new ImageView(this);
        topLogo.setImageResource(R.drawable.logo);
        topLogo.setContentDescription("Escudo Flanto");
        topLogo.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        topBar.addView(topLogo);
        TextView topTitle = text("Escudo Flanto", 19, TEXT, true);
        topTitle.setPadding(dp(12), 0, 0, 0);
        topBar.addView(topTitle);
        TextView topVersion = text("3.1", 13, MUTED, false);
        topVersion.setPadding(dp(8), dp(3), 0, 0);
        topBar.addView(topVersion);
        shell.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(6), dp(20), dp(28));
        scroll.addView(root);
        shell.addView(scroll);
        shell.addView(buildNav());
        setContentView(shell);
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(180).start();

        if (tab == 0) buildHome();
        else if (tab == 1) buildBlocked();
        else if (tab == 2) buildRules();
        else buildSettings();
    }

    private LinearLayout buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.parseColor("#0D101D"));
        nav.setPadding(dp(10), dp(8), dp(10), dp(12));
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_block,
                R.drawable.ic_nav_rules, R.drawable.ic_nav_settings};
        String[] tabs = {"Início", "Bloqueios", "Regras", "Ajustes"};
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(4), dp(6), dp(4), dp(6));
            item.setMinimumHeight(dp(56));
            if (i == tab) item.setBackground(rounded(SURFACE2, BORDER, 14));
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setColorFilter(i == tab ? CYAN : MUTED);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
            item.addView(icon);
            TextView label = text(tabs[i], 12, i == tab ? CYAN : MUTED, i == tab);
            label.setSingleLine(true);
            label.setGravity(Gravity.CENTER_HORIZONTAL);
            item.addView(label);
            item.setOnClickListener(v -> { tab = index; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            item.setLayoutParams(lp);
            nav.addView(item);
        }
        return nav;
    }

    // ---- Inicio ----
    private void buildHome() {
        int[] counts = store.todayCounts(System.currentTimeMillis());
        long lastBlocked = store.lastBlockedMs();
        String lastTime = lastBlocked == 0 ? "nenhuma"
                : new SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
                        .format(new Date(lastBlocked));
        // Banner de destaque, unico gradiente decorativo da tela.
        LinearLayout banner = card();
        banner.setBackgroundResource(R.drawable.header_bg);
        banner.setClipToOutline(true);
        banner.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(RADIUS));
            }
        });
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(16), dp(14), dp(16), dp(14));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setContentDescription("Logo do Escudo Flanto");
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(64)));
        banner.addView(logo);
        LinearLayout bannerText = new LinearLayout(this);
        bannerText.setOrientation(LinearLayout.VERTICAL);
        bannerText.setPadding(dp(14), 0, 0, 0);
        bannerText.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        boolean unavailable = !roleAvailable() && !dialerRole;
        String statusTitle = !cfg.enabled ? "Proteção desativada"
                : unavailable ? "Proteção indisponível"
                : totalActive ? "Você está protegido"
                : "Proteção parcial";
        bannerText.addView(text(statusTitle, 19, Color.WHITE, true));
        TextView sub = support(!cfg.enabled
                ? "Ligue para o spam voltar a ser bloqueado."
                : unavailable
                ? "Este aparelho não oferece os papéis de telefone e triagem."
                : totalActive
                ? "Proteção total ativa. Chamadas fora da agenda são rejeitadas. "
                  + "Total bloqueadas: " + counts[2]
                  + (lastBlocked == 0 ? "." : ". Última tentativa às " + lastTime + ".")
                : "Falta um acesso para a proteção ficar completa.");
        sub.setTextColor(Color.rgb(214, 220, 240));
        sub.setPadding(0, dp(3), 0, 0);
        bannerText.addView(sub);
        banner.addView(bannerText);
        root.addView(banner);

        if (!totalActive && cfg.enabled) {
            root.addView(primaryButton("Completar ativação",
                    v -> activateTotalProtection()));
        }

        // Metricas: 3 cards pequenos.
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.addView(metricCard(String.valueOf(counts[0]), "Bloqueadas hoje"));
        metrics.addView(metricCard(String.valueOf(counts[1]), "Permitidas hoje"));
        metrics.addView(metricCard(String.valueOf(store.prefixes().size()), "Faixas ativas"));
        root.addView(metrics);

        // Acao principal.
        if (cfg.enabled) {
            Button off = secondaryFull("Desativar proteção", v ->
                    confirm("Desativar a proteção?",
                            "Com a proteção desligada, ligação de spam pode tocar "
                                    + "normalmente. Você pode ligar de novo quando quiser.",
                            () -> { cfg.enabled = false; store.saveConfig(cfg); build(); }));
            off.setGravity(Gravity.CENTER);
            root.addView(off);
        } else {
            root.addView(primaryButton("Ativar proteção", v -> {
                cfg.enabled = true; store.saveConfig(cfg); build();
            }));
        }

        // Acoes secundarias.
        LinearLayout secondary = new LinearLayout(this);
        secondary.setOrientation(LinearLayout.HORIZONTAL);
        secondary.addView(secondaryButton("Compartilhar", v ->
                shareText("Relatório do Escudo Flanto\n"
                        + store.reportText(System.currentTimeMillis()))));
        secondary.addView(secondaryButton("Copiar", v ->
                copyText("relatório", store.reportText(System.currentTimeMillis()))));
        root.addView(secondary);

        // Atividade recente, do registro real do app.
        root.addView(sectionTitle("Atividade recente"));
        List<Store.Attempt> recent = new ArrayList<>();
        for (Store.Attempt a : store.attempts()) {
            recent.add(a);
            if (recent.size() >= 5) break;
        }
        if (recent.isEmpty()) {
            root.addView(emptyState("Nenhuma tentativa ainda",
                    "Quando o spam tentar, ele é bloqueado antes de tocar "
                            + "e aparece aqui com horário e motivo."));
        } else {
            LinearLayout list = card();
            list.setPadding(dp(16), dp(6), dp(16), dp(6));
            for (int i = 0; i < recent.size(); i++) {
                if (i > 0) list.addView(divider());
                list.addView(attemptRow(recent.get(i)));
            }
            root.addView(list);
            Button seeAll = smallButton("Ver todos os bloqueios", CYAN,
                    v -> { tab = 1; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(4), 0, 0);
            seeAll.setLayoutParams(lp);
            root.addView(seeAll);
        }
    }

    private LinearLayout metricCard(String number, String caption) {
        LinearLayout c = card();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), dp(8), dp(4), dp(8));
        c.setLayoutParams(lp);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(8), dp(14), dp(8), dp(14));
        TextView n = text(number, 26, TEXT, true);
        n.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(n);
        TextView cap = support(caption);
        cap.setGravity(Gravity.CENTER_HORIZONTAL);
        cap.setPadding(0, dp(3), 0, 0);
        c.addView(cap);
        return c;
    }

    private LinearLayout attemptRow(Store.Attempt a) {
        boolean blocked = "BLOQUEADA".equals(a.action);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView icon = text(blocked ? "⊘" : "✓", 16, blocked ? RED : GREEN, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(SURFACE2, 0, 999));
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        row.addView(icon);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        String shown = a.number == null || a.number.isEmpty()
                ? "Número oculto" : a.number;
        if (a.name != null && !a.name.isEmpty()) shown = a.name + " · " + shown;
        texts.addView(text(shown, 15, TEXT, true));
        String when = new SimpleDateFormat("dd/MM 'às' HH:mm",
                Locale.forLanguageTag("pt-BR")).format(new Date(a.atMs));
        TextView detail = support((blocked ? "Bloqueada" : "Liberada")
                + " · " + when + (a.reason == null || a.reason.isEmpty()
                ? "" : " · " + a.reason));
        detail.setPadding(0, dp(2), 0, 0);
        texts.addView(detail);
        row.addView(texts);
        return row;
    }

    // ---- Bloqueios ----
    private void buildBlocked() {
        root.addView(title("Bloqueios"));
        TextView intro = support("Quem tentou ligar, o que foi bloqueado e por quê.");
        intro.setPadding(dp(2), dp(4), dp(2), dp(6));
        root.addView(intro);

        buildStatsChart();

        root.addView(sectionTitle("Quem ligou"));
        if (store.attempts().isEmpty()) {
            root.addView(emptyState("Nenhuma ligação registrada",
                    "Quando o spam tentar, ele aparece aqui com horário, "
                            + "motivo e quantas vezes tentou."));
        } else {
            LinearLayout summaryCard = card();
            TextView summary = body(store.summary());
            summary.setTextIsSelectable(true);
            summaryCard.addView(summary);
            root.addView(summaryCard);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(secondaryButton("Copiar resumo", v ->
                    copyText("quem ligou", store.summary())));
            row.addView(secondaryButton("Compartilhar", v ->
                    shareText(store.summary())));
            root.addView(row);
        }

        root.addView(sectionTitle("Histórico de decisões"));
        TextView hint = support("Filtre por período e resultado, ou busque por número e motivo.");
        hint.setPadding(dp(2), 0, dp(2), dp(4));
        root.addView(hint);
        root.addView(chipRow(new String[]{"Tudo", "Hoje", "7 dias"}, filterPeriod,
                i -> { filterPeriod = i; build(); }));
        root.addView(chipRow(new String[]{"Todas", "Bloqueadas", "Liberadas"}, filterAction,
                i -> { filterAction = i; build(); }));
        EditText filter = new EditText(this);
        filter.setHint("Buscar por número ou motivo");
        styleInput(filter);
        root.addView(filter);
        LinearLayout historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        root.addView(historyList);
        Runnable renderHistory = () -> {
            historyList.removeAllViews();
            String q = filter.getText().toString().trim().toLowerCase(Locale.ROOT);
            long now = System.currentTimeMillis();
            List<Store.Attempt> shown = new ArrayList<>();
            for (Store.Attempt a : store.attempts()) {
                boolean blocked = "BLOQUEADA".equals(a.action)
                        || "SILENCIADA".equals(a.action);
                if (filterAction == 1 && !blocked) continue;
                if (filterAction == 2 && blocked) continue;
                if (filterPeriod == 1 && !sameDayUi(a.atMs, now)) continue;
                if (filterPeriod == 2 && now - a.atMs > 7L * 24 * 3600 * 1000) continue;
                String hay = (a.number + " " + a.name + " " + a.reason)
                        .toLowerCase(Locale.ROOT);
                if (!q.isEmpty() && !hay.contains(q)) continue;
                shown.add(a);
                if (shown.size() >= 50) break;
            }
            if (shown.isEmpty()) {
                historyList.addView(emptyState("Nada com esse filtro",
                        "Troque o período ou limpe a busca para ver o histórico."));
            } else {
                LinearLayout list = card();
                list.setPadding(dp(16), dp(6), dp(16), dp(6));
                for (int i = 0; i < shown.size(); i++) {
                    if (i > 0) list.addView(divider());
                    list.addView(attemptRow(shown.get(i)));
                }
                historyList.addView(list);
            }
        };
        root.addView(secondaryFull("Buscar", v -> renderHistory.run()));
        renderHistory.run();

        root.addView(sectionTitle("Ações rápidas"));
        java.util.LinkedHashSet<String> recentBlocked = new java.util.LinkedHashSet<>();
        for (Store.Attempt a : store.attempts()) {
            if ("BLOQUEADA".equals(a.action)
                    && Rules.normalize(a.number).length() >= 8) {
                recentBlocked.add(a.number);
            }
            if (recentBlocked.size() >= 8) break;
        }
        if (recentBlocked.isEmpty()) {
            root.addView(emptyState("Nenhum bloqueado recente",
                    "Quando houver número bloqueado, você poderá copiar, "
                            + "denunciar, liberar ou bloquear a faixa aqui."));
        }
        for (String num : recentBlocked) {
            LinearLayout item = card();
            item.addView(text(num, 16, TEXT, true));
            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.addView(smallButton("Copiar", TEXT, v -> copyText("número", num)));
            btns.addView(smallButton("Denunciar", TEXT, v -> {
                copyText("número", num);
                openIntent(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://www.naomeperturbe.com.br/")),
                        "Número copiado. Abra naomeperturbe.com.br no navegador.");
                toast("Número copiado. No site, cadastre seu número para "
                        + "parar telemarketing das empresas participantes.");
            }));
            btns.addView(smallButton("Liberar", GREEN, v -> {
                store.addWhitelist(num);
                toast(num + " entrou na lista branca.");
                build();
            }));
            btns.addView(smallButton("Bloquear faixa", RED, v -> {
                String head = Rules.normalize(num);
                if (head.length() >= 7) {
                    store.addLearnedPrefix(head.substring(0, 7));
                    toast("Faixa " + head.substring(0, 7) + " bloqueada.");
                    build();
                }
            }));
            item.addView(btns);
            root.addView(item);
        }
        TextView note = support("Denunciar abre o Não Me Perturbe, cadastro nacional "
                + "gratuito contra telemarketing de operadoras e bancos. Ele pede "
                + "cadastro com login, por isso o Escudo copia o número e abre o site.");
        note.setPadding(dp(2), dp(8), dp(2), 0);
        root.addView(note);

        root.addView(sectionTitle("Registro para denúncia"));
        LinearLayout logCard = card();
        TextView log = body(store.log());
        log.setTextSize(14);
        log.setTextIsSelectable(true);
        logCard.addView(log);
        root.addView(logCard);
        LinearLayout logBtns = new LinearLayout(this);
        logBtns.setOrientation(LinearLayout.HORIZONTAL);
        logBtns.addView(secondaryButton("Copiar registro", v ->
                copyText("bloqueadas", store.log())));
        Button clear = secondaryButton("Limpar registro", v ->
                confirm("Limpar o registro?",
                        "O registro de bloqueadas e o resumo de quem ligou "
                                + "serão apagados deste aparelho.",
                        () -> { store.clearLog(); build(); }));
        clear.setTextColor(RED);
        logBtns.addView(clear);
        root.addView(logBtns);
    }

    private interface ChipAction { void run(int index); }
    private LinearLayout chipRow(String[] labels, int selected, ChipAction action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            Button chip = smallButton(labels[i], i == selected ? CYAN : MUTED,
                    v -> action.run(index));
            if (i == selected) {
                chip.setBackground(rounded(SURFACE2, CYAN, 999));
            } else {
                chip.setBackground(rounded(SURFACE, BORDER, 999));
            }
            chip.setMinHeight(dp(48));
            row.addView(chip);
        }
        return row;
    }
    private boolean sameDayUi(long a, long b) {
        java.util.Calendar ca = java.util.Calendar.getInstance();
        java.util.Calendar cb = java.util.Calendar.getInstance();
        ca.setTimeInMillis(a); cb.setTimeInMillis(b);
        return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR)
                && ca.get(java.util.Calendar.DAY_OF_YEAR)
                == cb.get(java.util.Calendar.DAY_OF_YEAR);
    }
    private void buildStatsChart() {
        root.addView(sectionTitle("Estatísticas neste aparelho"));
        List<String[]> heads = store.topHeads(5);
        if (heads.isEmpty()) {
            root.addView(emptyState("Ainda sem tentativas",
                    "O gráfico nasce com as primeiras ligações bloqueadas."));
            return;
        }
        LinearLayout chart = card();
        chart.addView(text("Faixas que mais tentam", 15, TEXT, true));
        int max = Integer.parseInt(heads.get(0)[1]);
        for (String[] h : heads) chart.addView(barRow(h[0],
                Integer.parseInt(h[1]), max));
        TextView peak = text("Horários de pico", 15, TEXT, true);
        peak.setPadding(0, dp(14), 0, 0);
        chart.addView(peak);
        int[] periods = store.blockedByPeriod();
        String[] names = {"00h a 06h", "06h a 12h", "12h a 18h", "18h a 24h"};
        int pmax = 1;
        for (int v : periods) pmax = Math.max(pmax, v);
        for (int i = 0; i < 4; i++) chart.addView(barRow(names[i], periods[i], pmax));
        root.addView(chart);
    }

    private LinearLayout barRow(String name, int value, int max) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView n = support(name);
        n.setTextColor(TEXT);
        n.setLayoutParams(new LinearLayout.LayoutParams(dp(96),
                LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(n);
        LinearLayout track = new LinearLayout(this);
        track.setBackground(rounded(SURFACE2, 0, 6));
        track.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(10), 1f));
        View bar = new View(this);
        float frac = max == 0 ? 0f : Math.max(0.04f, (float) value / max);
        bar.setBackground(rounded(CYAN, 0, 6));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(10), frac));
        track.addView(bar);
        View rest = new View(this);
        rest.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(10), 1f - frac));
        track.addView(rest);
        row.addView(track);
        TextView v = text(String.valueOf(value), 14, CYAN, true);
        v.setPadding(dp(10), 0, 0, 0);
        v.setMinWidth(dp(32));
        v.setGravity(Gravity.END);
        row.addView(v);
        return row;
    }

    // ---- Regras ----
    private void buildRules() {
        root.addView(title("Regras"));
        TextView intro = support("Cada aparelho aprende as faixas de spam da própria "
                + "região. Nenhuma faixa de outro lugar vem embutida.");
        intro.setPadding(dp(2), dp(4), dp(2), dp(6));
        root.addView(intro);

        root.addView(sectionTitle("Proteção inteligente"));
        root.addView(toggleRow("Aprender faixas novas sozinho",
                "4 números diferentes bloqueados com o mesmo começo em 7 dias "
                        + "viram uma faixa bloqueada, removível quando quiser.",
                cfg.autoLearnPrefixes, (v, checked) -> {
                    cfg.autoLearnPrefixes = checked; store.saveConfig(cfg);
                }));
        root.addView(toggleRow("Quem insistir pode passar",
                "Desconhecido que ligar de novo em poucos minutos passa na segunda. "
                        + "Ajuda entrega e emergência, mas central que insiste também "
                        + "passaria. Não libera faixa bloqueada nem o modo Recados.",
                cfg.repeatPassEnabled, (v, checked) -> {
                    cfg.repeatPassEnabled = checked; store.saveConfig(cfg);
                }));
        LinearLayout repeatCard = card();
        repeatCard.addView(text("Janela de insistência", 15, TEXT, true));
        TextView repeatDesc = support("Em minutos, de 1 a 10.");
        repeatDesc.setPadding(0, dp(3), 0, dp(4));
        repeatCard.addView(repeatDesc);
        LinearLayout repeatRow = new LinearLayout(this);
        repeatRow.setOrientation(LinearLayout.HORIZONTAL);
        repeatRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText repeatMin = new EditText(this);
        repeatMin.setText(String.valueOf(cfg.repeatWindowMin));
        repeatMin.setInputType(InputType.TYPE_CLASS_NUMBER);
        styleInput(repeatMin);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                dp(96), LinearLayout.LayoutParams.WRAP_CONTENT);
        repeatMin.setLayoutParams(rlp);
        repeatRow.addView(repeatMin);
        Button saveRepeat = secondaryButton("Salvar", v -> {
            try {
                int m = Integer.parseInt(repeatMin.getText().toString().trim());
                if (m < 1 || m > 10) { toast("Use de 1 a 10 minutos."); return; }
                cfg.repeatWindowMin = m; store.saveConfig(cfg);
                toast("Janela salva: " + m + " minutos.");
            } catch (Exception e) { toast("Digite só o número de minutos."); }
        });
        repeatRow.addView(saveRepeat);
        repeatCard.addView(repeatRow);
        root.addView(repeatCard);

        root.addView(sectionTitle("Horários e modos"));
        root.addView(toggleRow("Madrugada silenciosa",
                "Nesse horário só contato salvo, lista branca e emergência tocam.",
                cfg.quietEnabled, (v, checked) -> {
                    cfg.quietEnabled = checked; store.saveConfig(cfg);
                }));
        root.addView(hourCard("Horário da madrugada",
                cfg.quietStartMin, cfg.quietEndMin, (s, e) -> {
                    cfg.quietStartMin = s; cfg.quietEndMin = e;
                    store.saveConfig(cfg);
                    toast("Horário da madrugada salvo.");
                }));
        root.addView(toggleRow("Bloquear número oculto",
                "Ligação sem identificação cai antes de tocar.",
                cfg.blockHidden, (v, checked) -> {
                    cfg.blockHidden = checked; store.saveConfig(cfg);
                }));
        root.addView(toggleRow("Bloquear internacional desconhecido",
                "Contato salvo de outro país continua tocando.",
                cfg.blockInternational, (v, checked) -> {
                    cfg.blockInternational = checked; store.saveConfig(cfg);
                }));
        root.addView(toggleRow("Modo só contatos",
                "Só contato salvo e emergência tocam. A lista branca também não toca.",
                cfg.contactsOnly, (v, checked) -> {
                    cfg.contactsOnly = checked; store.saveConfig(cfg); build();
                }));
        root.addView(toggleRow("Vibrar ao bloquear",
                "Vibração curta a cada bloqueio. Desligado, o spam cai em silêncio total.",
                cfg.vibrateOnBlock, (v, checked) -> {
                    cfg.vibrateOnBlock = checked; store.saveConfig(cfg);
                }));
        TextView emergencyNote = support("Número de emergência, como 190 e 192, nunca "
                + "é bloqueado, em nenhum modo. Também não dá para salvar faixa que "
                + "alcançaria número de emergência.");
        emergencyNote.setPadding(dp(2), dp(8), dp(2), 0);
        root.addView(emergencyNote);

        buildRulesLists();
    }

    private interface HourAction { void run(int start, int end); }

    private LinearLayout hourCard(String title, int startMin, int endMin,
                                  HourAction save) {
        LinearLayout c = card();
        c.addView(text(title, 15, TEXT, true));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);
        EditText start = hourField(startMin);
        EditText end = hourField(endMin);
        TextView das = support("Das");
        das.setPadding(0, 0, dp(8), 0);
        row.addView(das);
        row.addView(start);
        TextView ate = support("até");
        ate.setPadding(dp(10), 0, dp(8), 0);
        row.addView(ate);
        row.addView(end);
        Button btn = secondaryButton("Salvar", v -> {
            Integer s = parseHour(start.getText().toString());
            Integer e = parseHour(end.getText().toString());
            if (s == null || e == null) { toast("Use o formato 23:00"); return; }
            save.run(s, e);
        });
        row.addView(btn);
        c.addView(row);
        return c;
    }

    private void buildRulesLists() {
        root.addView(sectionTitle("Aprender com seu histórico"));
        LinearLayout learn = card();
        TextView learnDesc = body("O Escudo olha os últimos 90 dias do seu histórico "
                + "de ligações, ignora contato salvo e ligação atendida, e sugere as "
                + "faixas que mais tentaram. Nada sai do celular.");
        learn.addView(learnDesc);
        if (store.importedAtMs() > 0) {
            TextView done = support("Histórico já importado neste aparelho. "
                    + "Pode importar de novo quando quiser atualizar.");
            done.setPadding(0, dp(8), 0, 0);
            learn.addView(done);
        }
        Button importBtn = secondaryFull("Aprender com meu histórico de ligações",
                v -> importCallHistory());
        importBtn.setGravity(Gravity.CENTER);
        learn.addView(importBtn);
        root.addView(learn);

        List<String[]> suggestions = store.prefixSuggestions();
        if (!suggestions.isEmpty()) {
            root.addView(sectionTitle("Faixas sugeridas"));
            for (String[] s : suggestions) {
                LinearLayout item = card();
                item.addView(text("Faixa " + s[0], 16, TEXT, true));
                TextView info = support(s[1] + " números diferentes · "
                        + s[2] + " tentativa(s) neste aparelho");
                info.setPadding(0, dp(3), 0, dp(4));
                item.addView(info);
                LinearLayout btns = new LinearLayout(this);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                btns.addView(smallButton("Bloquear faixa", RED, v -> {
                    store.addLearnedPrefix(s[0]); build();
                }));
                btns.addView(smallButton("Ignorar", TEXT, v -> {
                    store.ignorePrefix(s[0]); build();
                }));
                item.addView(btns);
                root.addView(item);
            }
            root.addView(secondaryFull("Bloquear todas as faixas sugeridas", v -> {
                for (String[] s : suggestions) store.addLearnedPrefix(s[0]);
                build();
            }));
        }

        java.util.Set<String> learned = store.learnedPrefixes();
        List<String[]> prefixRows = new ArrayList<>();
        List<String> sortedPrefixes = new ArrayList<>(store.prefixes());
        Collections.sort(sortedPrefixes);
        for (String px : sortedPrefixes) {
            prefixRows.add(new String[]{px,
                    learned.contains(px) ? "Aprendida aqui" : "Manual"});
        }
        sectionList("Faixas bloqueadas", prefixRows,
                "Todo número que começa com a faixa cai antes de tocar. "
                        + "O 0303 é o prefixo nacional de telemarketing e pode ser removido.",
                "Digite a faixa, por exemplo 06900000",
                text -> {
                    if (Rules.prefixWouldBlockEmergency(text)) {
                        toast("Faixa curta demais ou alcançaria número de emergência.");
                        return;
                    }
                    store.addPrefix(text); build();
                },
                text -> { store.removePrefix(text); build(); });

        sectionList("Lista branca", rowsOf(store.whitelist(), "Sempre toca"),
                "Número importante que não está salvo na agenda. No modo Recados "
                        + "bloqueando todas, a lista branca também cai na caixa postal.",
                "Digite o número",
                text -> { store.addWhitelist(text); build(); },
                text -> { store.removeWhitelist(text); build(); });

        sectionList("Emergência", rowsOf(store.emergency(), "Sempre toca"),
                "Família e trabalho. Toca mesmo no modo Recados e no horário de sono.",
                "Digite o número",
                text -> { store.addEmergency(text); build(); },
                text -> { store.removeEmergency(text); build(); });
    }

    private List<String[]> rowsOf(java.util.Set<String> items, String origin) {
        List<String> sorted = new ArrayList<>(items);
        Collections.sort(sorted);
        List<String[]> rows = new ArrayList<>();
        for (String s : sorted) rows.add(new String[]{s, origin});
        return rows;
    }

    private interface TextAction { void run(String text); }

    /** Lista padrao: secao, linhas numero/origem/acao, input e Adicionar. */
    private void sectionList(String title, List<String[]> items, String hint,
                             String inputHint, TextAction add, TextAction remove) {
        root.addView(sectionTitle(title));
        TextView h = support(hint);
        h.setPadding(dp(2), 0, dp(2), dp(4));
        root.addView(h);
        if (items.isEmpty()) {
            root.addView(emptyState("Nada aqui ainda",
                    "Adicione abaixo se precisar."));
        } else {
            LinearLayout list = card();
            list.setPadding(dp(16), dp(4), dp(16), dp(4));
            for (int i = 0; i < items.size(); i++) {
                if (i > 0) list.addView(divider());
                String[] item = items.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(8), 0, dp(8));
                LinearLayout texts = new LinearLayout(this);
                texts.setOrientation(LinearLayout.VERTICAL);
                texts.setLayoutParams(new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                texts.addView(text(item[0], 16, TEXT, true));
                TextView origin = support(item[1]);
                origin.setPadding(0, dp(2), 0, 0);
                texts.addView(origin);
                row.addView(texts);
                Button del = smallButton("Remover", RED, v ->
                        confirm("Remover " + item[0] + "?",
                                "Esta regra deixa de valer na hora. "
                                        + "Você pode adicionar de novo depois.",
                                () -> remove.run(item[0])));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                del.setLayoutParams(dlp);
                del.setPadding(dp(14), dp(6), dp(14), dp(6));
                row.addView(del);
                list.addView(row);
            }
            root.addView(list);
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setHint(inputHint);
        styleInput(input);
        root.addView(input);
        root.addView(primaryButton("Adicionar", v -> {
            String text = input.getText().toString().trim();
            if (Rules.normalize(text).length() < 4) {
                toast("Número curto demais.");
                return;
            }
            add.run(text);
        }));
    }

    // ---- Ajustes e diagnostico ----
    private void buildSettings() {
        root.addView(title("Ajustes"));
        TextView intro = support("Diagnóstico, ativação e testes do Escudo neste aparelho.");
        intro.setPadding(dp(2), dp(4), dp(2), dp(6));
        root.addView(intro);

        root.addView(sectionTitle("Diagnóstico"));
        LinearLayout diag = card();
        diag.setPadding(dp(16), dp(8), dp(16), dp(8));
        diag.addView(statusRow("App padrão de telefone",
                dialerRole ? "Ativo" : "Falta", dialerRole));
        diag.addView(divider());
        diag.addView(statusRow("Papel de triagem",
                role ? "Ativo" : "Falta", role));
        diag.addView(divider());
        diag.addView(statusRow("Permissões",
                permsOk && contactsPerm ? "Ok" : "Falta", permsOk && contactsPerm));
        diag.addView(divider());
        diag.addView(statusRow("Bateria irrestrita",
                batteryOk && !bgRestricted ? "Ok" : "Falta",
                batteryOk && !bgRestricted));
        diag.addView(divider());
        diag.addView(statusRow("Proteção total",
                totalActive ? "Ativa" : "Incompleta", totalActive));
        root.addView(diag);

        Button detailsBtn = secondaryFull(showTechDetails
                ? "Ocultar detalhes técnicos" : "Ver detalhes técnicos", v -> {
            showTechDetails = !showTechDetails;
            build();
        });
        detailsBtn.setGravity(Gravity.CENTER);
        root.addView(detailsBtn);
        if (showTechDetails) {
            List<String> savedPrefixes = new ArrayList<>(store.prefixes());
            Collections.sort(savedPrefixes);
            LinearLayout tech = card();
            TextView techText = body(
                    "Versão do app: 3.1\n"
                    + "Aparelho: " + Build.MANUFACTURER + " " + Build.MODEL
                    + ", Android " + Build.VERSION.RELEASE
                    + " (API " + Build.VERSION.SDK_INT + ")\n"
                    + "App de telefone padrão é o Escudo: " + (dialerRole ? "sim" : "não") + "\n"
                    + "App de telefone padrão: " + defaultDialer() + "\n"
                    + "Papel de triagem ativo: " + (role ? "sim" : "não") + "\n"
                    + "Papel de triagem disponível: " + (roleAvailable() ? "sim" : "não") + "\n"
                    + "Serviço de triagem declarado: " + (serviceDeclared() ? "sim" : "não") + "\n"
                    + "Acesso a notificações: " + (notifAccess ? "sim" : "não") + "\n"
                    + "Permissões: " + (permsOk ? "todas concedidas" : "faltando") + "\n"
                    + "Permissão de contatos: " + (contactsPerm ? "concedida" : "negada") + "\n"
                    + "Bateria sem restrição: " + (batteryOk ? "sim" : "não") + "\n"
                    + "Segundo plano restrito: " + (bgRestricted ? "sim" : "não") + "\n"
                    + "Estado no Android: " + standbyLabel() + "\n"
                    + "Usuário desbloqueado: " + (userUnlocked() ? "sim" : "não") + "\n"
                    + "Proteção ligada: " + (cfg.enabled ? "sim" : "não") + "\n"
                    + "Proteção total: " + (cfg.totalProtection ? "ligada" : "desligada") + "\n"
                    + "Fora da agenda: " + (cfg.totalProtection || cfg.rejectUnknown
                            ? "rejeitar sem tocar" : "só silenciar") + "\n"
                    + "Modo Recados: " + (cfg.recadosEnabled ? "ligado" : "desligado") + "\n"
                    + "Horário de sono: " + (cfg.sleepEnabled ? "ligado" : "desligado") + "\n"
                    + "Faixas bloqueadas: " + savedPrefixes + "\n"
                    + "Lista branca: " + store.whitelist().size()
                    + " número(s). Emergência: " + store.emergency().size() + " número(s).");
            techText.setTextSize(14);
            techText.setTextIsSelectable(true);
            tech.addView(techText);
            root.addView(tech);
            LinearLayout diagCard = card();
            TextView diagText = body(store.diagText());
            diagText.setTextSize(14);
            diagText.setTextIsSelectable(true);
            diagCard.addView(diagText);
            root.addView(diagCard);
            LinearLayout inCallCard = card();
            TextView inCallText = body(store.inCallDiagText());
            inCallText.setTextSize(14);
            inCallText.setTextIsSelectable(true);
            inCallCard.addView(inCallText);
            root.addView(inCallCard);
            LinearLayout notifCard = card();
            TextView notifText = body(store.notifDiagText());
            notifText.setTextSize(14);
            notifText.setTextIsSelectable(true);
            notifCard.addView(notifText);
            root.addView(notifCard);
            TextView printHint = support("Se uma ligação tocar ou mostrar a tela, abra "
                    + "os detalhes técnicos e mande print. Eles mostram se o Android "
                    + "chamou o serviço, a decisão e o tempo de resposta.");
            printHint.setPadding(dp(2), dp(6), dp(2), 0);
            root.addView(printHint);
        }

        root.addView(sectionTitle("Ativação guiada"));
        TextView actHint = support("Um toque por acesso, na ordem que importa.");
        actHint.setPadding(dp(2), 0, dp(2), dp(4));
        root.addView(actHint);
        root.addView(stepButton(permsOk,
                "Permitir contatos, telefone, registro e notificações",
                v -> requestMissingPermissions()));
        root.addView(stepButton(dialerRole, "Virar app de telefone padrão",
                v -> requestDialerRole()));
        root.addView(stepButton(role, "Papel de identificador de chamadas e spam",
                v -> requestRole()));
        root.addView(stepButton(notifAccess,
                "Acesso a notificações, apagar alerta de spam",
                v -> openNotificationAccess()));
        root.addView(stepButton(batteryOk, "Bateria sem restrição",
                v -> requestBatteryUnrestricted()));
        root.addView(secondaryFull("Abrir apps padrão do Android", v ->
                openIntent(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                        "Abra Configurações, Apps, Apps padrão, Identificação de chamadas e spam.")));
        root.addView(secondaryFull("Abrir configurações do Escudo no Android", v ->
                openIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(Uri.parse("package:" + getPackageName())),
                        "Abra Configurações, Apps, Escudo Flanto.")));
        root.addView(secondaryFull("Abrir discador do Escudo", v ->
                startActivity(new Intent(this, DialerActivity.class))));

        root.addView(sectionTitle("Proteção"));
        root.addView(toggleRow("Proteção ligada",
                "Desligada, nenhuma ligação é bloqueada.",
                cfg.enabled, (v, checked) -> {
                    cfg.enabled = checked; store.saveConfig(cfg); build();
                }));
        root.addView(toggleRow("Proteção total",
                "Só contato salvo, lista branca e emergência tocam. O resto é "
                        + "rejeitado sem tocar, sem vibrar e sem mostrar a tela.",
                cfg.totalProtection, (v, checked) -> {
                    cfg.totalProtection = checked;
                    if (checked) { cfg.enabled = true; cfg.rejectUnknown = true; }
                    store.saveConfig(cfg); build();
                }));

        root.addView(sectionTitle("Modo Recados"));
        TextView recadosDesc = support("Ligação bloqueada cai na caixa postal da "
                + "operadora, onde a pessoa pode deixar recado de voz. O app não grava "
                + "recado, o Android não permite. Aqui fica o registro de quem ligou.");
        recadosDesc.setPadding(dp(2), 0, dp(2), dp(4));
        root.addView(recadosDesc);
        root.addView(toggleRow("Modo Recados ligado", "",
                cfg.recadosEnabled, (v, checked) -> {
                    cfg.recadosEnabled = checked; store.saveConfig(cfg);
                }));
        LinearLayout scopeCard = card();
        scopeCard.addView(text("Quem cai na caixa postal", 15, TEXT, true));
        RadioGroup scope = new RadioGroup(this);
        RadioButton all = radio("Todas as ligações, inclusive contatos. Só emergência toca.");
        RadioButton unknownOnly = radio("Só número fora da agenda. Contato salvo toca.");
        scope.addView(all);
        scope.addView(unknownOnly);
        scope.check(cfg.recadosAll ? all.getId() : unknownOnly.getId());
        scope.setOnCheckedChangeListener((g, id) -> {
            cfg.recadosAll = id == all.getId(); store.saveConfig(cfg);
        });
        scopeCard.addView(scope);
        root.addView(scopeCard);

        LinearLayout unknownCard = card();
        unknownCard.addView(text("Número fora da agenda", 15, TEXT, true));
        RadioGroup mode = new RadioGroup(this);
        RadioButton reject = radio("Rejeitar a ligação, nem toca.");
        RadioButton silence = radio("Só silenciar, aparece na tela sem tocar.");
        mode.addView(reject);
        mode.addView(silence);
        mode.check(cfg.rejectUnknown ? reject.getId() : silence.getId());
        mode.setOnCheckedChangeListener((g, id) -> {
            cfg.rejectUnknown = id == reject.getId(); store.saveConfig(cfg);
        });
        unknownCard.addView(mode);
        root.addView(unknownCard);

        root.addView(sectionTitle("Horário de sono"));
        root.addView(toggleRow("Usar horário de sono",
                "Nesse horário só contato salvo e lista branca tocam.",
                cfg.sleepEnabled, (v, checked) -> {
                    cfg.sleepEnabled = checked; store.saveConfig(cfg);
                }));
        root.addView(hourCard("Horário de sono pós plantão",
                cfg.sleepStartMin, cfg.sleepEndMin, (s, e) -> {
                    cfg.sleepStartMin = s; cfg.sleepEndMin = e;
                    store.saveConfig(cfg);
                    toast("Horário salvo.");
                }));

        buildTestSection();
        buildBackupSection();
        root.addView(sectionTitle("Privacidade e suporte"));
        LinearLayout priv = card();
        priv.addView(body("Todo o processamento é local, neste aparelho. "
                + "Nenhum dado sai do celular sem a sua autorização específica. "
                + "Sem rastreador, sem anúncio e sem permissão desnecessária."));
        TextView privSub = support("O Escudo reduz ligações indesejadas, mas nenhum "
                + "app pode garantir bloqueio absoluto em todas as situações.");
        privSub.setPadding(0, dp(8), 0, 0);
        priv.addView(privSub);
        root.addView(priv);
        root.addView(secondaryFull("Site oficial: flanto.com.br", v ->
                openIntent(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://flanto.com.br")),
                        "Abra flanto.com.br no navegador.")));
        TextView version = support("Escudo Flanto 3.1 · Proteção local contra spam");
        version.setGravity(Gravity.CENTER_HORIZONTAL);
        version.setPadding(0, dp(10), 0, 0);
        root.addView(version);
    }

    private Button stepButton(boolean done, String label, View.OnClickListener l) {
        Button b = secondaryFull((done ? "✓  " : "○  ") + label, l);
        if (done) b.setTextColor(MUTED);
        return b;
    }

    private RadioButton radio(String label) {
        RadioButton r = new RadioButton(this);
        r.setText(label);
        r.setTextSize(15);
        r.setPadding(0, dp(6), 0, dp(6));
        styleToggle(r);
        return r;
    }

    private void buildTestSection() {
        root.addView(sectionTitle("Testar sem ligação real"));
        EditText testInput = new EditText(this);
        testInput.setInputType(InputType.TYPE_CLASS_PHONE);
        testInput.setHint("Digite um número para simular");
        styleInput(testInput);
        root.addView(testInput);
        LinearLayout outCard = card();
        TextView testOut = body("O resultado da simulação aparece aqui.");
        testOut.setTextSize(14);
        testOut.setTextIsSelectable(true);
        outCard.addView(testOut);
        root.addView(secondaryFull("Testar decisão para este número", v -> {
            String raw = testInput.getText().toString().trim();
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60
                    + cal.get(java.util.Calendar.MINUTE);
            Rules.Decision d = Rules.decide(raw, false, cfg,
                    store.whitelist(), store.prefixes(),
                    new ArrayList<>(), System.currentTimeMillis(), nowMin,
                    store.emergency());
            testOut.setText(raw + " → normalizado " + Rules.normalize(raw) + " → "
                    + (d.action == Rules.Action.REJECT ? "Bloqueada"
                       : d.action == Rules.Action.SILENCE ? "Silenciada" : "Liberada, toca")
                    + " (" + d.reason + ")\n"
                    + "O teste supõe número fora da agenda e das listas. Se estiver "
                    + "salvo como contato, na lista branca ou na emergência, ele toca.\n"
                    + "Papel de triagem agora: " + (hasRole() ? "ativo" : "inativo")
                    + ". Sem o papel ativo, o Android nem chama o Escudo.");
        }));
        root.addView(secondaryFull("Rodar simulação completa", v -> {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int nowMin = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60
                    + cal.get(java.util.Calendar.MINUTE);
            long nowMs = System.currentTimeMillis();
            StringBuilder sb = new StringBuilder();
            sb.append(simLine("Contato salvo", "69900001111", true, cfg, nowMs, nowMin));
            sb.append(simLine("Desconhecido", "69900002222", false, cfg, nowMs, nowMin));
            sb.append(simLine("Número oculto", "", false, cfg, nowMs, nowMin));
            sb.append(simLine("Internacional desconhecido", "+14155550123", false, cfg, nowMs, nowMin));
            sb.append(simLine("Emergência 190", "190", false, cfg, nowMs, nowMin));
            Rules.Config repeatCfg = store.config();
            repeatCfg.repeatPassEnabled = true;
            List<Rules.Recent> insisted = new ArrayList<>();
            insisted.add(new Rules.Recent("69900003333", nowMs - 120_000,
                    Rules.SOURCE_SCREENING));
            Rules.Decision rd = Rules.decide("69900003333", false, repeatCfg,
                    store.whitelist(), store.prefixes(), insisted, nowMs, nowMin,
                    store.emergency(), Rules.SOURCE_SCREENING);
            sb.append("Insistiu em 2 minutos, com a opção ligada: ")
              .append(rd.action == Rules.Action.ALLOW ? "Liberada" : "Bloqueada")
              .append(" (").append(rd.reason).append(")\n");
            Rules.Config quietCfg = store.config();
            quietCfg.quietEnabled = true;
            Rules.Decision qd = Rules.decide("69900004444", false, quietCfg,
                    store.whitelist(), store.prefixes(), new ArrayList<>(),
                    nowMs, 2 * 60, store.emergency());
            sb.append("Desconhecido às 02:00, madrugada ligada: ")
              .append(qd.action == Rules.Action.REJECT ? "Bloqueada" : "Liberada")
              .append(" (").append(qd.reason).append(")\n");
            sb.append("Números da simulação são fictícios e nenhuma ligação é feita.");
            testOut.setText(sb.toString());
        }));
        root.addView(outCard);
    }

    private void buildBackupSection() {
        root.addView(sectionTitle("Backup das suas regras"));
        TextView desc = support("Copie o backup e guarde onde quiser. Para restaurar, "
                + "copie o texto do backup e toque em restaurar. Serve para trocar de "
                + "celular ou indicar o app já configurado.");
        desc.setPadding(dp(2), 0, dp(2), dp(4));
        root.addView(desc);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(secondaryButton("Copiar backup", v ->
                copyText("backup", store.exportRules())));
        row.addView(secondaryButton("Compartilhar", v ->
                shareText(store.exportRules())));
        root.addView(row);
        root.addView(secondaryFull("Restaurar backup do texto copiado", v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            CharSequence text = null;
            if (cm != null && cm.hasPrimaryClip()
                    && cm.getPrimaryClip().getItemCount() > 0) {
                text = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            }
            if (text != null && text.toString().contains("ESCUDO-FLANTO-REGRAS")) {
                final String backup = text.toString();
                confirm("Restaurar backup?",
                        "As regras atuais serão trocadas pelas do backup copiado.",
                        () -> {
                            if (store.importRules(backup)) {
                                toast("Regras restauradas do backup.");
                            }
                            build();
                        });
            } else toast("Não achei um backup válido no texto copiado.");
        }));
    }

    // ---- Utilidades ----
    private void copyText(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast("Copiado.");
        }
    }
    private void shareText(String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        openIntent(Intent.createChooser(i, "Compartilhar"),
                "Nenhum app para compartilhar neste celular.");
    }
    private void importCallHistory() {
        if (!perm(Manifest.permission.READ_CALL_LOG)) {
            toast("Permita o registro de chamadas para o Escudo aprender "
                    + "com o seu histórico.");
            requestMissingPermissions();
            return;
        }
        toast("Lendo seu histórico de ligações neste aparelho...");
        new Thread(() -> {
            List<String> numbers = new ArrayList<>();
            try {
                long since = System.currentTimeMillis() - 90L * 24 * 3600 * 1000;
                android.database.Cursor c = getContentResolver().query(
                        CallLog.Calls.CONTENT_URI,
                        new String[]{CallLog.Calls.NUMBER, CallLog.Calls.TYPE,
                                CallLog.Calls.DURATION},
                        CallLog.Calls.DATE + " >= ?",
                        new String[]{String.valueOf(since)},
                        CallLog.Calls.DATE + " DESC");
                java.util.Set<String> seenContact = new java.util.HashSet<>();
                int scanned = 0;
                if (c != null) {
                    while (c.moveToNext() && scanned < 3000) {
                        scanned++;
                        String num = c.getString(0);
                        int type = c.getInt(1);
                        long duration = c.getLong(2);
                        if (num == null) continue;
                        String n = Rules.normalize(num);
                        if (n.length() < 9 || Rules.isEmergencyService(num)) continue;
                        boolean suspicious = type == CallLog.Calls.MISSED_TYPE
                                || type == CallLog.Calls.BLOCKED_TYPE
                                || type == CallLog.Calls.REJECTED_TYPE
                                || (type == CallLog.Calls.INCOMING_TYPE && duration == 0);
                        if (!suspicious) continue;
                        if (Rules.inWhitelist(n, store.whitelist())
                                || Rules.inWhitelist(n, store.emergency())) continue;
                        if (!seenContact.contains(n)) {
                            seenContact.add(n);
                            if (ContactLookup.savedContactName(this, num) != null) continue;
                        } else if (numbers.contains(n)) {
                            numbers.add(n);
                            continue;
                        }
                        numbers.add(n);
                    }
                    c.close();
                }
            } catch (Throwable ignored) { }
            final int count = numbers.size();
            store.saveImportedNumbers(numbers, System.currentTimeMillis());
            runOnUiThread(() -> {
                toast(count == 0
                        ? "Nenhuma tentativa suspeita no histórico de 90 dias."
                        : "Histórico lido: " + count + " tentativa(s). "
                          + "Veja as faixas sugeridas abaixo.");
                build();
            });
        }).start();
    }
    private String simLine(String name, String number, boolean isContact,
                           Rules.Config c, long nowMs, int nowMin) {
        Rules.Decision d = Rules.decide(number, isContact, c,
                store.whitelist(), store.prefixes(), new ArrayList<>(),
                nowMs, nowMin, store.emergency());
        return name + ": "
                + (d.action == Rules.Action.REJECT ? "Bloqueada"
                   : d.action == Rules.Action.SILENCE ? "Silenciada" : "Liberada, toca")
                + " (" + d.reason + ")\n";
    }
    private EditText hourField(int minutes) {
        EditText e = new EditText(this);
        e.setText(String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60));
        e.setInputType(InputType.TYPE_CLASS_DATETIME
                | InputType.TYPE_DATETIME_VARIATION_TIME);
        styleInput(e);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(92), LinearLayout.LayoutParams.WRAP_CONTENT);
        e.setLayoutParams(lp);
        e.setGravity(Gravity.CENTER);
        return e;
    }
    private Integer parseHour(String s) {
        try {
            String[] p = s.trim().split(":");
            int h = Integer.parseInt(p[0]);
            int m = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            if (h < 0 || h > 23 || m < 0 || m > 59) return null;
            return h * 60 + m;
        } catch (Exception e) { return null; }
    }
    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
