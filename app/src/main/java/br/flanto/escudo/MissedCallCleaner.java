package br.flanto.escudo;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.0: limpeza do rastro do spam. 2.1: limpeza sob rajada.
 *
 * Mesmo rejeitada, alguns fabricantes ainda criam notificacao de chamada
 * perdida e linha no historico. O Escudo guarda os numeros bloqueados
 * recentes e apaga esse rastro: notificacao pelo acesso a notificacoes e
 * linha do historico pelo registro de chamadas, quando o usuario liberar.
 *
 * Caso real 15/12/2026: rajada de spam 08:22 a 08:25, o numero
 * 069900000002 ligou 3 vezes as 08:24 e a notificacao de chamada perdida
 * escapou. Causas provaveis combinadas: o numero so entrava na lista de
 * bloqueados recentes depois de responder a triagem e gravar diagnostico
 * e registro em disco, entao a notificacao podia nascer antes do registro
 * e o ouvinte nao casava nada; e a leitura e escrita da lista sem trava
 * perdia entradas quando triagem e telefone padrao registravam ao mesmo
 * tempo no meio da rajada. Correcoes: memoria primeiro, sincrono, antes
 * de responder ou rejeitar; escrita com trava; e varredura de notificacoes
 * com debounce depois de cada bloqueio, para pegar a que nasceu cedo.
 */
final class MissedCallCleaner {
    private static final String PREFS = "escudo";
    // 3.1 caso real 16/12/2026: numero de prefixo bloqueado as 10:22 e a
    // notificacao de perdida da Xiaomi ainda estava na tela as 13:06,
    // postada/atualizada muito depois do bloqueio. A janela de 15 minutos
    // ja tinha expirado e a limpeza nao casava mais o numero. Bloqueado
    // recente agora vale 12 horas para casar notificacao tardia; a
    // limpeza do historico segue curta, para nao apagar linha antiga.
    private static final long WINDOW_MS = 12L * 60L * 60L * 1000L;
    private static final long CALL_LOG_WINDOW_MS = 15L * 60L * 1000L;

    /** Bloqueados recentes em memoria: a fonte que o ouvinte le primeiro. */
    private static final ConcurrentHashMap<String, Long> MEMORY =
            new ConcurrentHashMap<>();
    private static final Object LOCK = new Object();

    private MissedCallCleaner() {}

    private static long lastVibrateMs = 0;
    /** 2.2 vibracao curta opcional ao bloquear, uma vez por ligacao. */
    static synchronized void vibrateOnce(Context ctx, long nowMs) {
        if (nowMs - lastVibrateMs < 3000) return;
        lastVibrateMs = nowMs;
        try {
            android.os.Vibrator v = (android.os.Vibrator)
                    ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(android.os.VibrationEffect.createOneShot(
                        60, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Throwable ignored) { }
    }

    static void rememberBlocked(Context ctx, String number, long nowMs) {
        String n = Rules.normalize(number);
        if (n.isEmpty()) return;
        // Memoria primeiro e sincrono: quem chama faz isso ANTES de
        // responder a triagem ou rejeitar, entao quando a notificacao de
        // perdida nascer o numero ja esta aqui, mesmo sob rajada.
        MEMORY.put(n, nowMs);
        pruneMemory(nowMs);
        synchronized (LOCK) {
            try {
                Context de = ctx.createDeviceProtectedStorageContext();
                SharedPreferences sp = de.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String old = sp.getString("blockedRecent", "");
                StringBuilder sb = new StringBuilder();
                sb.append(n).append('@').append(nowMs);
                if (old != null && !old.isEmpty()) {
                    for (String part : old.split(";")) {
                        String[] kv = part.split("@");
                        if (kv.length != 2) continue;
                        try {
                            long at = Long.parseLong(kv[1]);
                            if (nowMs - at <= WINDOW_MS && !kv[0].equals(n)) {
                                sb.append(';').append(part);
                            }
                        } catch (NumberFormatException ignored) { }
                    }
                }
                sp.edit().putString("blockedRecent", sb.toString()).apply();
            } catch (Throwable ignored) { }
        }
        // Varredura com debounce: se a notificacao nasceu antes do
        // registro, ou o fabricante demora a posta-la, ela cai na
        // varredura seguinte em vez de ficar na tela.
        EscudoNotificationListener.scheduleSweeps();
        // O historico pode ser gravado segundos depois da rejeicao.
        final Context app = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> deleteCallLogRows(app, n), 4000);
        new Handler(Looper.getMainLooper()).postDelayed(
                () -> deleteCallLogRows(app, n), 15000);
    }

    private static void pruneMemory(long nowMs) {
        for (Map.Entry<String, Long> e : MEMORY.entrySet()) {
            if (nowMs - e.getValue() > WINDOW_MS) MEMORY.remove(e.getKey(), e.getValue());
        }
    }

    static List<String> blockedRecent(Context ctx) {
        long now = System.currentTimeMillis();
        pruneMemory(now);
        Set<String> out = new HashSet<>(MEMORY.keySet());
        try {
            Context de = ctx.createDeviceProtectedStorageContext();
            SharedPreferences sp = de.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString("blockedRecent", "");
            if (raw != null) {
                for (String part : raw.split(";")) {
                    String[] kv = part.split("@");
                    if (kv.length != 2) continue;
                    try {
                        if (now - Long.parseLong(kv[1]) <= WINDOW_MS) out.add(kv[0]);
                    } catch (NumberFormatException ignored) { }
                }
            }
        } catch (Throwable ignored) { }
        return new ArrayList<>(out);
    }

    /** O texto da notificacao cita algum numero bloqueado recente? */
    static boolean matchesBlocked(Context ctx, String text) {
        return Rules.notificationMatchesBlocked(text, blockedRecent(ctx));
    }

    private static void deleteCallLogRows(Context ctx, String normalized) {
        try {
            if (ctx.checkSelfPermission(Manifest.permission.READ_CALL_LOG)
                    != PackageManager.PERMISSION_GRANTED) return;
            if (ctx.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG)
                    != PackageManager.PERMISSION_GRANTED) return;
            long since = System.currentTimeMillis() - CALL_LOG_WINDOW_MS;
            List<Long> ids = new ArrayList<>();
            try (Cursor c = ctx.getContentResolver().query(
                    CallLog.Calls.CONTENT_URI,
                    new String[]{CallLog.Calls._ID, CallLog.Calls.NUMBER},
                    CallLog.Calls.DATE + " >= ?",
                    new String[]{String.valueOf(since)}, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        String num = c.getString(1);
                        if (num != null && Rules.sameNumber(normalized, num)) {
                            ids.add(c.getLong(0));
                        }
                    }
                }
            }
            for (Long id : ids) {
                ctx.getContentResolver().delete(CallLog.Calls.CONTENT_URI,
                        CallLog.Calls._ID + " = ?",
                        new String[]{String.valueOf(id)});
            }
        } catch (Throwable ignored) { }
    }
}
