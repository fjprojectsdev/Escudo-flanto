package br.flanto.escudo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.VideoProfile;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/**
 * 2.0: o Escudo como app de telefone padrao (ROLE_DIALER).
 *
 * Por que: so com o papel de triagem, quem mostra a tela de chamada e a
 * notificacao de chamada perdida e o discador do fabricante. Se a triagem
 * atrasar ou o fabricante ignorar skipNotification, o spam aparece na tela
 * e vira chamada perdida, defeito visto em 12/12/2026 com a faixa
 * 069000004xx. Como telefone padrao, toda ligacao chega aqui primeiro:
 * spam e rejeitado antes de qualquer tela, toque, vibracao ou notificacao,
 * e contato permitido toca com a tela do proprio Escudo.
 */
public class EscudoInCallService extends InCallService {
    static final String CHANNEL = "chamadas";
    static final int NOTIF_ID = 42;

    private static EscudoInCallService instance;
    private static Call currentCall;
    private static String currentNumber = "";
    private static String currentName = "";
    private static boolean currentSilenced = false;
    private final Set<Call> rejected = new HashSet<>();
    private Ringtone ringtone;
    private Vibrator vibrator;

    static Call currentCall() { return currentCall; }
    static String currentNumber() { return currentNumber; }
    static String currentName() { return currentName; }
    static EscudoInCallService instance() { return instance; }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        createChannel();
    }

    @Override
    public void onDestroy() {
        stopRinging();
        cancelNotification();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL,
                "Chamadas do Escudo Flanto", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Tela de chamada de quem pode tocar");
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);
    }

    private static String numberOf(Call call) {
        try {
            if (call.getDetails() != null && call.getDetails().getHandle() != null) {
                String n = call.getDetails().getHandle().getSchemeSpecificPart();
                return n == null ? "" : n;
            }
        } catch (Throwable ignored) { }
        return "";
    }

    @Override
    public void onCallAdded(Call call) {
        super.onCallAdded(call);
        instance = this;
        final String number = numberOf(call);
        final long now = System.currentTimeMillis();
        try {
            Store store = new Store(this);
            Rules.Config cfg = store.config();
            Calendar cal = Calendar.getInstance();
            int nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
            // 3.1: quem manda e a direcao informada pelo Android, nao o
            // estado. Estado desconhecido de nao contato passa pela regra
            // e e rejeitado, em vez de cair como ligacao feita pelo dono.
            int direction = call.getDetails() == null
                    ? Rules.DIR_UNKNOWN : call.getDetails().getCallDirection();
            int state = call.getState();
            String directionLabel = direction == Rules.DIR_INCOMING ? "recebida"
                    : direction == Rules.DIR_OUTGOING ? "feita por você"
                    : "desconhecida (" + direction + ")";
            boolean incoming = Rules.treatAsIncoming(direction, state);
            String contactName = incoming
                    ? ContactLookup.savedContactName(this, number) : null;
            Rules.Decision d = incoming
                    ? Rules.decide(number, contactName != null, cfg,
                            store.whitelist(), store.prefixes(), store.recent(),
                            now, nowMin, store.emergency(), Rules.SOURCE_INCALL)
                    : new Rules.Decision(Rules.Action.ALLOW, "ligação feita por você", null);

            if (incoming && d.action == Rules.Action.REJECT
                    && !Rules.callInProgress(state)) {
                // Segunda barreira, agora com a ligacao na mao: rejeita sem
                // abrir tela, sem tocar, sem vibrar e sem notificacao.
                rejected.add(call);
                // 2.1: registrar antes de rejeitar, para a notificacao de
                // perdida ja nascer casando com a lista de bloqueados.
                MissedCallCleaner.rememberBlocked(this, number, now);
                try { call.reject(false, null); }
                catch (Throwable e) {
                    try { call.disconnect(); } catch (Throwable ignored) { }
                }
                store.saveInCallDiag(number, "REJEITADA NO TELEFONE PADRÃO",
                        d.reason, now, directionLabel, state);
                store.addRecent(number, now, Rules.SOURCE_INCALL);
                if (d.autoPrefix != null) store.addLearnedPrefix(d.autoPrefix);
                store.recordDecision(number, contactName, "BLOQUEADA", d.reason, now);
                if (cfg.vibrateOnBlock) MissedCallCleaner.vibrateOnce(this, now);
                return;
            }

            currentCall = call;
            currentNumber = number;
            currentName = contactName == null ? "" : contactName;
            currentSilenced = incoming && d.action == Rules.Action.SILENCE;
            store.saveInCallDiag(number,
                    currentSilenced ? "SILENCIADA, TELA SEM TOQUE" : "LIBERADA, TOCA",
                    d.reason, now, directionLabel, state);
            if (d.autoPrefix != null) store.addLearnedPrefix(d.autoPrefix);
            if (incoming) {
                store.recordDecision(number, contactName,
                        currentSilenced ? "SILENCIADA" : "LIBERADA", d.reason, now);
            }

            call.registerCallback(new Call.Callback() {
                @Override public void onStateChanged(Call c, int state) {
                    onCallState(c, state);
                }
            });
            onCallState(call, call.getState());
        } catch (Throwable e) {
            // Em erro interno com ligacao recebida desconhecida, rejeita.
            // Contato e emergencia ja teriam sido liberados pela regra; se
            // nem a regra rodou, proteger vem primeiro, que e o pedido.
            try {
                String contactName = ContactLookup.savedContactName(this, number);
                Store store = new Store(this);
                if (contactName == null
                        && !Rules.inWhitelist(number, store.emergency())
                        && !Rules.inWhitelist(number, store.whitelist())) {
                    rejected.add(call);
                    MissedCallCleaner.rememberBlocked(this, number, now);
                    try { call.reject(false, null); }
                    catch (Throwable e2) {
                        try { call.disconnect(); } catch (Throwable ignored) { }
                    }
                    store.saveInCallDiag(number, "REJEITADA POR SEGURANÇA",
                            "erro interno: " + e.getClass().getSimpleName(), now);
                    store.recordDecision(number, null, "BLOQUEADA",
                            "erro interno, rejeitada", now);
                    return;
                }
            } catch (Throwable ignored) { }
            currentCall = call;
            currentNumber = number;
            currentName = "";
            currentSilenced = false;
            call.registerCallback(new Call.Callback() {
                @Override public void onStateChanged(Call c, int state) {
                    onCallState(c, state);
                }
            });
            onCallState(call, call.getState());
        }
    }

    private void onCallState(Call call, int state) {
        if (rejected.contains(call)) return;
        if (state == Call.STATE_RINGING) {
            if (!currentSilenced) startRinging();
            showIncoming();
        } else if (state == Call.STATE_DIALING
                || state == Call.STATE_CONNECTING
                || state == Call.STATE_ACTIVE
                || state == Call.STATE_HOLDING) {
            stopRinging();
            showOngoing();
        } else if (state == Call.STATE_DISCONNECTED
                || state == Call.STATE_DISCONNECTING) {
            stopRinging();
            cancelNotification();
            if (currentCall == call) {
                currentCall = null;
                currentNumber = "";
                currentName = "";
                currentSilenced = false;
            }
        }
    }

    @Override
    public void onCallRemoved(Call call) {
        super.onCallRemoved(call);
        rejected.remove(call);
        if (currentCall == call) {
            stopRinging();
            cancelNotification();
            currentCall = null;
            currentNumber = "";
            currentName = "";
            currentSilenced = false;
        }
    }

    private PendingIntent activityIntent() {
        Intent i = new Intent(this, CallActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent actionIntent(String action, int code) {
        Intent i = new Intent(this, CallActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(this, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private String displayName() {
        if (!currentName.isEmpty()) return currentName;
        return currentNumber.isEmpty() ? "Número oculto" : currentNumber;
    }

    private void showIncoming() {
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(displayName())
                .setContentText(currentSilenced
                        ? "Chamada silenciada pelo Escudo" : "Chamada recebida")
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(activityIntent())
                .setFullScreenIntent(activityIntent(), true)
                .addAction(new Notification.Action.Builder(null, "Atender",
                        actionIntent(CallActionReceiver.ANSWER, 2)).build())
                .addAction(new Notification.Action.Builder(null, "Recusar",
                        actionIntent(CallActionReceiver.DECLINE, 3)).build());
        notifyCall(b.build());
        // Com o aparelho desbloqueado alguns fabricantes nao abrem a tela
        // cheia so pela notificacao; tentar abrir direto tambem.
        try {
            Intent i = new Intent(this, CallActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
        } catch (Throwable ignored) { }
    }

    private void showOngoing() {
        Notification.Builder b = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(displayName())
                .setContentText("Chamada em andamento")
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(activityIntent())
                .addAction(new Notification.Action.Builder(null, "Encerrar",
                        actionIntent(CallActionReceiver.DECLINE, 3)).build());
        notifyCall(b.build());
    }

    private void notifyCall(Notification n) {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, n);
        } catch (Throwable ignored) { }
    }

    void cancelNotification() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Throwable ignored) { }
    }

    private void startRinging() {
        try {
            if (ringtone == null) {
                Uri uri = RingtoneManager.getActualDefaultRingtoneUri(this,
                        RingtoneManager.TYPE_RINGTONE);
                if (uri == null) uri = RingtoneManager.getDefaultUri(
                        RingtoneManager.TYPE_RINGTONE);
                if (uri != null) {
                    ringtone = RingtoneManager.getRingtone(this, uri);
                    if (ringtone != null) {
                        ringtone.setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build());
                        if (Build.VERSION.SDK_INT >= 28) ringtone.setLooping(true);
                    }
                }
            }
            if (ringtone != null && !ringtone.isPlaying()) ringtone.play();
        } catch (Throwable ignored) { }
        try {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 700, 500, 700, 500};
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                } else {
                    vibrator.vibrate(pattern, 0);
                }
            }
        } catch (Throwable ignored) { }
    }

    void stopRinging() {
        try { if (ringtone != null && ringtone.isPlaying()) ringtone.stop(); }
        catch (Throwable ignored) { }
        try { if (vibrator != null) vibrator.cancel(); }
        catch (Throwable ignored) { }
    }

    static void answerCurrent() {
        Call c = currentCall;
        if (c != null) {
            try { c.answer(VideoProfile.STATE_AUDIO_ONLY); }
            catch (Throwable ignored) { }
        }
        if (instance != null) instance.stopRinging();
    }

    static void declineCurrent() {
        Call c = currentCall;
        if (instance != null) {
            instance.stopRinging();
            instance.cancelNotification();
        }
        if (c != null) {
            try {
                if (c.getState() == Call.STATE_RINGING) c.reject(false, null);
                else c.disconnect();
            } catch (Throwable e) {
                try { c.disconnect(); } catch (Throwable ignored) { }
            }
        }
    }

    static boolean toggleSpeaker() {
        if (instance == null) return false;
        try {
            CallAudioState s = instance.getCallAudioState();
            boolean speaker = s != null
                    && s.getRoute() == CallAudioState.ROUTE_SPEAKER;
            instance.setAudioRoute(speaker
                    ? CallAudioState.ROUTE_EARPIECE
                    : CallAudioState.ROUTE_SPEAKER);
            return !speaker;
        } catch (Throwable e) {
            return false;
        }
    }

    static boolean toggleMute() {
        if (instance == null) return false;
        try {
            CallAudioState s = instance.getCallAudioState();
            boolean muted = s != null && s.isMuted();
            instance.setMuted(!muted);
            return !muted;
        } catch (Throwable e) {
            return false;
        }
    }
}
