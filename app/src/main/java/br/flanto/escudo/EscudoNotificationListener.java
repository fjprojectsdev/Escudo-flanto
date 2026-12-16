package br.flanto.escudo;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashSet;
import java.util.Set;

/**
 * 2.0: acesso a notificacoes para apagar o alerta de chamada perdida do
 * spam bloqueado. So cancela notificacao de telefone cujo texto cita
 * numero bloqueado nos ultimos minutos. Nada sai do celular.
 *
 * 2.1, caso real 15/12/2026, rajada 08:22 a 08:25: a notificacao de
 * perdida do 069900000002 escapou. Tres frentes:
 * 1. O filtro de pacote nao conhecia o discador da Xiaomi, que posta a
 *    perdida como com.android.contacts, nem a categoria oficial de
 *    chamada perdida. Agora categoria de chamada ou perdida de qualquer
 *    pacote, e pacotes conhecidos de telefone, entram na conferencia; o
 *    cancelamento continua exigindo o numero bloqueado no texto.
 * 2. Notificacao que nasce antes do registro do bloqueio nao casava e
 *    ficava. Agora ela entra numa fila de reconferencia com debounce,
 *    1, 3, 8 e 20 segundos, e cai assim que o numero consta bloqueado.
 * 3. Cada bloqueio agenda varredura das notificacoes ativas com
 *    debounce, entao rajada nao vira enxurrada de varreduras nem deixa
 *    uma perdida orfa na tela.
 */
public class EscudoNotificationListener extends NotificationListenerService {

    private static EscudoNotificationListener instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> recheckQueued = new HashSet<>();
    private boolean sweepScheduled = false;

    @Override
    public void onListenerConnected() {
        instance = this;
        // 3.1: reconectou, varre na hora e agenda a serie longa. Perdid
        // postada enquanto o ouvinte estava morto cai aqui.
        sweepActive();
        scheduleSweeps();
    }

    /**
     * 3.1: abrir o app tambem varre. Se o ouvinte estiver morto, pede
     * reconexao ao Android; ao reconectar, onListenerConnected varre.
     */
    static void sweepOnAppOpen(Context ctx) {
        EscudoNotificationListener self = instance;
        if (self != null) {
            self.sweepActive();
            scheduleSweeps();
            return;
        }
        try {
            requestRebind(new ComponentName(ctx,
                    EscudoNotificationListener.class));
        } catch (Throwable ignored) { }
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
    }

    /**
     * Chamado a cada bloqueio; coalesce rajada numa serie de varreduras.
     * 3.1 serie longa: fabricante pode postar/atualizar a perdida minutos
     * depois (caso 16/12/2026). A trava so segura os primeiros 10
     * segundos; as varreduras tardias continuam e um bloqueio novo
     * agenda serie nova.
     */
    static void scheduleSweeps() {
        EscudoNotificationListener self = instance;
        if (self == null) return;
        synchronized (self) {
            if (self.sweepScheduled) return;
            self.sweepScheduled = true;
        }
        long[] delays = {300L, 1500L, 4000L, 10000L, 30000L, 60000L,
                180000L, 600000L};
        for (int i = 0; i < delays.length; i++) {
            final boolean unlock = delays[i] == 10000L;
            self.handler.postDelayed(() -> {
                self.sweepActive();
                if (unlock) {
                    synchronized (self) { self.sweepScheduled = false; }
                }
            }, delays[i]);
        }
    }

    private void sweepActive() {
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active == null) return;
            for (StatusBarNotification sbn : active) {
                if (sbn != null && isCallNotification(sbn)
                        && MissedCallCleaner.matchesBlocked(this, textOf(sbn))) {
                    cancelNotification(sbn.getKey());
                    diag(sbn, "cancelada na varredura");
                }
            }
        } catch (Throwable ignored) { }
    }

    /** 3.1 diagnostico: pacote, categoria e destino, sem texto/numero. */
    private void diag(StatusBarNotification sbn, String outcome) {
        try {
            Notification n = sbn.getNotification();
            new Store(this).saveNotifDiag(sbn.getPackageName(),
                    n == null || n.category == null ? "(sem categoria)"
                            : n.category,
                    outcome, System.currentTimeMillis());
        } catch (Throwable ignored) { }
    }

    private static boolean isPhonePackage(String pkg) {
        if (pkg == null) return false;
        String p = pkg.toLowerCase();
        return p.contains("dialer") || p.contains("telecom")
                || p.equals("com.android.phone")
                || p.contains("incallui") || p.contains("telephony")
                // Xiaomi/HyperOS: o discador e a perdida saem do app de
                // contatos do sistema, que o filtro antigo nao conhecia.
                || p.equals("com.android.contacts")
                || p.contains("miui") && p.contains("contact");
    }

    private boolean isCallNotification(StatusBarNotification sbn) {
        if (getPackageName().equals(sbn.getPackageName())) return false;
        Notification n = sbn.getNotification();
        if (n != null && (Notification.CATEGORY_MISSED_CALL.equals(n.category)
                || Notification.CATEGORY_CALL.equals(n.category))) {
            return true;
        }
        return isPhonePackage(sbn.getPackageName());
    }

    private static String textOf(StatusBarNotification sbn) {
        StringBuilder text = new StringBuilder();
        try {
            Notification n = sbn.getNotification();
            if (n == null) return "";
            if (n.tickerText != null) text.append(n.tickerText).append(' ');
            Bundle ex = n.extras;
            if (ex != null) {
                CharSequence[] parts = {
                        ex.getCharSequence(Notification.EXTRA_TITLE),
                        ex.getCharSequence(Notification.EXTRA_TEXT),
                        ex.getCharSequence(Notification.EXTRA_BIG_TEXT),
                        ex.getCharSequence(Notification.EXTRA_SUB_TEXT),
                        ex.getCharSequence(Notification.EXTRA_TITLE_BIG),
                        ex.getCharSequence(Notification.EXTRA_INFO_TEXT),
                };
                for (CharSequence part : parts) {
                    if (part != null) text.append(part).append(' ');
                }
                CharSequence[] lines = ex.getCharSequenceArray(
                        Notification.EXTRA_TEXT_LINES);
                if (lines != null) {
                    for (CharSequence line : lines) {
                        if (line != null) text.append(line).append(' ');
                    }
                }
            }
        } catch (Throwable ignored) { }
        return text.toString();
    }

    private static boolean looksLikeMissedCall(StatusBarNotification sbn, String text) {
        Notification n = sbn.getNotification();
        if (n != null && Notification.CATEGORY_MISSED_CALL.equals(n.category)) {
            return true;
        }
        String t = text.toLowerCase();
        return t.contains("perdida") || t.contains("missed")
                || t.contains("não atendida") || t.contains("nao atendida");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            instance = this;
            if (sbn == null || !isCallNotification(sbn)) return;
            String text = textOf(sbn);
            if (MissedCallCleaner.matchesBlocked(this, text)) {
                cancelNotification(sbn.getKey());
                diag(sbn, "cancelada ao nascer");
                return;
            }
            // Nasceu antes do registro do bloqueio, comum sob rajada:
            // reconfere com debounce em vez de deixar passar.
            if (!looksLikeMissedCall(sbn, text)) {
                diag(sbn, "vista, nao parecia chamada perdida");
                return;
            }
            diag(sbn, "vista, em reconferencia");
            final String key = sbn.getKey();
            synchronized (recheckQueued) {
                if (!recheckQueued.add(key)) return;
            }
            // 3.1 reconferencia longa: ate 10 minutos, casando com a
            // janela de bloqueados recentes de 12 horas.
            long[] delays = {1000L, 3000L, 8000L, 20000L, 60000L,
                    180000L, 600000L};
            for (int i = 0; i < delays.length; i++) {
                final boolean last = i == delays.length - 1;
                handler.postDelayed(() -> {
                    try {
                        StatusBarNotification[] active = getActiveNotifications();
                        if (active != null) {
                            for (StatusBarNotification cur : active) {
                                if (cur != null && key.equals(cur.getKey())
                                        && MissedCallCleaner.matchesBlocked(
                                                this, textOf(cur))) {
                                    cancelNotification(key);
                                    diag(cur, "cancelada na reconferencia");
                                    break;
                                }
                            }
                        }
                    } catch (Throwable ignored) { }
                    if (last) {
                        synchronized (recheckQueued) { recheckQueued.remove(key); }
                    }
                }, delays[i]);
            }
        } catch (Throwable ignored) { }
    }
}
