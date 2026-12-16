package br.flanto.escudo;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.IBinder;
import android.provider.ContactsContract;
import android.telecom.Call;
import android.telecom.CallScreeningService;

import java.util.Calendar;

public class ScreeningService extends CallScreeningService {

    // 1.6: marca de nascimento do processo. Se a ligacao chega segundos
    // depois, o processo estava frio, suspeito classico de resposta lenta
    // e tela de chamada aparecendo mesmo com decisao de bloqueio.
    static final long PROCESS_START_MS = System.currentTimeMillis();

    @Override
    public void onCreate() {
        super.onCreate();
        // Aquece o cache das preferencias antes da ligacao chegar, para a
        // decisao na triagem nao esperar leitura de disco.
        try {
            Store store = new Store(this);
            store.config();
            store.prefixes();
            store.whitelist();
            store.emergency();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        // Prova de que o Telecom conectou no servico, mesmo se a ligacao
        // nao chegar a onScreenCall. 1.6: gravacao assincrona, nunca
        // segurar a conexao do Telecom esperando disco.
        try { new Store(this).saveServiceBound(System.currentTimeMillis()); }
        catch (Throwable ignored) { }
        return super.onBind(intent);
    }

    private static String directionLabel(int direction) {
        if (direction == Call.Details.DIRECTION_INCOMING) return "recebida";
        if (direction == Call.Details.DIRECTION_OUTGOING) return "feita por você";
        return "desconhecida (" + direction + ")";
    }

    @Override
    public void onScreenCall(Call.Details details) {
        long startNs = System.nanoTime();
        boolean responded = false;
        String number = "";
        Store store = null;
        long now = System.currentTimeMillis();
        try {
            String handleScheme = "";
            if (details.getHandle() != null) {
                number = details.getHandle().getSchemeSpecificPart();
                if (number == null) number = "";
                handleScheme = details.getHandle().getScheme();
                if (handleScheme == null) handleScheme = "";
            }
            String normalized = Rules.normalize(number);
            store = new Store(this);
            // 1.6: NADA de disco antes de responder. A 1.5 gravava o
            // diagnostico com commit sincrono antes da decisao; com o
            // processo frio isso podia estourar o prazo de triagem do
            // Android, o discador mostrava a tela de chamada e a resposta
            // de rejeicao chegava tarde, embora o registro mostrasse
            // bloqueio. Caso real 12/12/2026, 12:53: 06900000618, prefixo
            // bloqueado, tela apareceu e o registro marcou bloqueada.
            // Agora: decide em memoria, responde, e so depois grava tudo.
            final String fNumber = number;
            final String fNormalized = normalized;
            final String fDirection = directionLabel(details.getCallDirection());
            final String fScheme = handleScheme;
            final Store fStore = store;
            final long processAgeMs = now - PROCESS_START_MS;
            java.lang.Runnable saveStart = () -> {
                try {
                    fStore.saveDiagStart(fNumber, fNormalized, fDirection,
                            fScheme, now, processAgeMs);
                } catch (Throwable ignored) { }
            };

            if (details.getCallDirection() == Call.Details.DIRECTION_OUTGOING) {
                respondToCall(details, new CallResponse.Builder().build());
                responded = true;
                saveStart.run();
                store.saveDiag(number, normalized, "LIBERADA, TOCA",
                        "ligação feita por você", now, elapsedMs(startNs));
                return;
            }
            // DIRECTION_INCOMING e tambem DIRECTION_UNKNOWN sao triados.
            Rules.Config cfg = store.config();
            Calendar cal = Calendar.getInstance();
            int nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);

            // Caminho rapido e obrigatorio para faixa bloqueada: rejeita de
            // imediato, sem consultar a agenda. So a prova de diagnostico
            // acima e gravada antes, poucos milissegundos.
            // Rejeita sempre, mesmo no modo so silenciar: silenciar mostrava
            // a tela de chamada, vibrava e virava chamada perdida, defeito
            // relatado em 11/12/2026 com o numero 06900000437. Emergencia e
            // lista branca continuam vencendo a faixa.
            if (cfg.enabled && !normalized.isEmpty()
                    && !Rules.inWhitelist(normalized, store.emergency())
                    && !Rules.inWhitelist(normalized, store.whitelist())) {
                String prefix = Rules.matchingPrefix(normalized, store.prefixes());
                if (prefix != null) {
                    String reason = "prefixo bloqueado " + prefix;
                    // 2.1: registrar o bloqueio em memoria ANTES de
                    // responder. A notificacao de perdida pode nascer
                    // logo apos a resposta; se o registro viesse depois
                    // das gravacoes em disco, ela escapava sob rajada.
                    MissedCallCleaner.rememberBlocked(this, number, now);
                    respond(details, Rules.Action.REJECT);
                    responded = true;
                    long ms = elapsedMs(startNs);
                    saveStart.run();
                    store.saveDiag(number, normalized, "REJEITADA", reason, now, ms);
                    store.addRecent(number, now, Rules.SOURCE_SCREENING);
                    store.recordDecision(number, null, "BLOQUEADA", reason, now);
                    if (cfg.vibrateOnBlock) MissedCallCleaner.vibrateOnce(this, now);
                    return;
                }
            }

            String contactName = savedContactName(number);
            boolean isContact = contactName != null;
            Rules.Decision d = Rules.decide(number, isContact, cfg,
                    store.whitelist(), store.prefixes(), store.recent(), now, nowMin,
                    store.emergency(), Rules.SOURCE_SCREENING);

            // 2.1: bloqueio registrado em memoria antes da resposta, para
            // a notificacao de perdida ja nascer casando com a lista.
            if (d.action == Rules.Action.REJECT) {
                MissedCallCleaner.rememberBlocked(this, number, now);
            }
            // Responde primeiro; grava depois. Nada de disco ou agenda entre
            // a decisao e a resposta a triagem. O Android espera no maximo
            // 5 segundos; depois disso a ligacao toca normalmente.
            respond(details, d.action);
            responded = true;
            long ms = elapsedMs(startNs);
            saveStart.run();
            store.saveDiag(number, normalized, actionLabel(d.action), d.reason, now, ms);

            if (!isContact && !normalized.isEmpty()) {
                store.addRecent(number, now, Rules.SOURCE_SCREENING);
            }
            if (d.autoPrefix != null) store.addLearnedPrefix(d.autoPrefix);
            if (d.action == Rules.Action.REJECT) {
                store.recordDecision(number, contactName, "BLOQUEADA", d.reason, now);
                if (cfg.vibrateOnBlock) MissedCallCleaner.vibrateOnce(this, now);
            } else if (d.action == Rules.Action.SILENCE) {
                store.recordDecision(number, contactName, "SILENCIADA", d.reason, now);
            } else {
                store.recordDecision(number, contactName, "LIBERADA", d.reason, now);
            }
        } catch (Throwable e) {
            // Nunca deixar a triagem sem resposta por causa de erro interno:
            // sem resposta, o Android espera 5 segundos e a chamada toca.
            // Na duvida, rejeita, que e a finalidade do Escudo.
            // 1.5: captura qualquer erro, nao so Exception, e grava o erro
            // no diagnostico mesmo se a segunda resposta tambem falhar.
            String error = e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : ": " + e.getMessage());
            if (!responded) {
                try {
                    MissedCallCleaner.rememberBlocked(this, number, now);
                    respond(details, Rules.Action.REJECT);
                    responded = true;
                    if (store == null) store = new Store(this);
                    store.saveDiagStart(number, Rules.normalize(number), "", "",
                            now, now - PROCESS_START_MS);
                    store.saveDiag(number, Rules.normalize(number), "REJEITADA",
                            "erro interno na triagem, rejeitada por seguranca",
                            now, elapsedMs(startNs), error);
                } catch (Throwable e2) {
                    try {
                        if (store == null) store = new Store(this);
                        store.saveDiag(number, Rules.normalize(number),
                                "ERRO, RESPOSTA AO ANDROID FALHOU",
                                "a ligação pode ter tocado por este erro",
                                now, elapsedMs(startNs),
                                error + " | segunda falha: "
                                        + e2.getClass().getSimpleName()
                                        + (e2.getMessage() == null ? ""
                                                : ": " + e2.getMessage()));
                    } catch (Throwable ignored) {
                    }
                }
            } else {
                try {
                    if (store == null) store = new Store(this);
                    store.saveDiag(number, Rules.normalize(number),
                            "RESPONDIDA, ERRO DEPOIS DA RESPOSTA",
                            "erro ao gravar registro depois de responder",
                            now, elapsedMs(startNs), error);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static long elapsedMs(long startNs) {
        return Math.max(0, (System.nanoTime() - startNs) / 1_000_000L);
    }

    private static String actionLabel(Rules.Action a) {
        switch (a) {
            case REJECT: return "REJEITADA";
            case SILENCE: return "SILENCIADA";
            default: return "LIBERADA, TOCA";
        }
    }

    /**
     * Resposta imediata a triagem. Rejeitada nao toca, nao vibra e nao
     * mostra tela de chamada: disallow mais reject, pulando notificacao e
     * historico. Observacao honesta: o Android so honra pular o historico
     * para app de triagem da operadora ou do sistema, entao a chamada pode
     * aparecer no historico como bloqueada mesmo rejeitada sem tocar.
     * Silenciada, usada so para desconhecido fora de faixa quando o usuario
     * escolhe esse modo, mostra a tela sem tocar.
     */
    private void respond(Call.Details details, Rules.Action action) {
        CallResponse.Builder b = new CallResponse.Builder();
        switch (action) {
            case REJECT:
                // Resposta canonica de rejeicao. Sem setSilenceCall junto:
                // silenciar so faz sentido em chamada nao bloqueada e a
                // combinacao confundia a leitura do defeito de 11/12/2026.
                b.setDisallowCall(true)
                 .setRejectCall(true)
                 .setSkipNotification(true)
                 .setSkipCallLog(true);
                break;
            case SILENCE:
                b.setSilenceCall(true)
                 .setSkipNotification(true);
                break;
            default:
                break;
        }
        respondToCall(details, b.build());
    }

    /**
     * Nome do contato salvo, ou null se o numero nao esta na agenda.
     * 1.4: nao confia so no PhoneLookup, que casa numero parecido. Confere
     * os numeros reais do contato achado e so libera se algum for o mesmo
     * numero, com DDD. Sem permissao de contatos, ninguem e contato e a
     * protecao total rejeita, por isso a tela inicial cobra a permissao.
     */
    private String savedContactName(String number) {
        if (number == null || number.isEmpty()) return null;
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) return null;
        Uri uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        String contactId = null;
        String name = null;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{ContactsContract.PhoneLookup._ID,
                        ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                contactId = c.getString(0);
                name = c.getString(1);
            }
        } catch (Throwable e) {
            return null;
        }
        if (contactId == null) return null;
        try (Cursor c = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                new String[]{contactId}, null)) {
            if (c != null) {
                while (c.moveToNext()) {
                    String saved = c.getString(0);
                    if (saved != null && Rules.sameNumber(number, saved)) {
                        return name == null || name.isEmpty() ? "" : name;
                    }
                }
            }
        } catch (Throwable e) {
            return null;
        }
        return null;
    }
}
