package br.flanto.escudo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Pure decision logic, no Android deps, so it can be unit tested on the JVM. */
public final class Rules {

    public enum Action { ALLOW, SILENCE, REJECT }

    public static final class Decision {
        public final Action action;
        public final String reason;
        public final String autoPrefix; // non-null when burst detection created a prefix block
        Decision(Action a, String r, String p) { action = a; reason = r; autoPrefix = p; }
    }

    public static final class Config {
        public boolean enabled = true;
        public boolean rejectUnknown = true;   // true = reject, false = silence
        public boolean sleepEnabled = false;
        public int sleepStartMin = 8 * 60;     // minutes from midnight
        public int sleepEndMin = 16 * 60;
        public boolean recadosEnabled = false; // modo recados: rejeita para cair na caixa postal
        public boolean recadosAll = true;      // true = todas, inclusive contatos; false = so fora da agenda
        // Protecao total (1.4): todo numero fora da agenda, da lista branca
        // e da emergencia e REJEITADO, sem tocar, sem vibrar e sem tela de
        // chamada, mesmo se o modo antigo estiver em "so silenciar".
        public boolean totalProtection = true;
        // 2.2: tudo novo que pode bloquear ligacao legitima vem
        // configuravel, com padrao seguro explicado na tela.
        public boolean autoLearnPrefixes = true;  // aprender faixa nova sozinho
        public boolean repeatPassEnabled = false; // desconhecido que insiste passa
        public int repeatWindowMin = 5;           // janela da insistencia
        public boolean quietEnabled = false;      // madrugada: so contato toca
        public int quietStartMin = 23 * 60;
        public int quietEndMin = 7 * 60;
        public boolean blockHidden = true;        // numero oculto cai
        public boolean blockInternational = false;// internacional desconhecido cai
        public boolean contactsOnly = false;      // so contato e emergencia tocam
        public boolean vibrateOnBlock = false;    // vibracao curta ao bloquear
    }

    // 3.1: origem do registro recente. As duas barreiras (triagem e
    // telefone padrao) decidem a MESMA ligacao; sem origem, o registro
    // da primeira virava "insistencia" para a segunda e liberava spam.
    public static final int SOURCE_UNKNOWN = 0;
    public static final int SOURCE_SCREENING = 1;
    public static final int SOURCE_INCALL = 2;
    // Registro da outra barreira so conta como insistencia depois disto:
    // antes, e a mesma ligacao decidida duas vezes.
    public static final long SAME_CALL_GUARD_MS = 90_000L;

    /** One recent unknown call, for burst detection. */
    public static final class Recent {
        public final String number; public final long atMs; public final int source;
        public Recent(String n, long t) { this(n, t, SOURCE_UNKNOWN); }
        public Recent(String n, long t, int s) { number = n; atMs = t; source = s; }
    }

    // Direcao/estado espelham android.telecom (Details.DIRECTION_* e
    // Call.STATE_*), como inteiros para a logica seguir testavel na JVM.
    public static final int DIR_UNKNOWN = 0;
    public static final int DIR_INCOMING = 1;
    public static final int DIR_OUTGOING = 2;
    public static final int ST_NEW = 0;
    public static final int ST_DIALING = 1;
    public static final int ST_RINGING = 2;
    public static final int ST_HOLDING = 3;
    public static final int ST_ACTIVE = 4;
    public static final int ST_DISCONNECTED = 7;
    public static final int ST_CONNECTING = 10;

    /**
     * 3.1 segunda barreira: recebida e quem a direcao diz, nao o estado.
     * Antes, estado diferente de RINGING/NEW caia como "ligacao feita por
     * voce" e liberava sem decidir. Agora: direcao de saida e saida;
     * direcao de entrada e entrada; direcao desconhecida so e saida nos
     * estados inequivocos de discagem, o resto (inclusive estado
     * desconhecido) e tratado como recebida e passa pela regra, entao
     * nao contato em estado desconhecido e rejeitado pela protecao.
     */
    public static boolean treatAsIncoming(int direction, int state) {
        if (direction == DIR_OUTGOING) return false;
        if (direction == DIR_INCOMING) return true;
        return state != ST_DIALING && state != ST_CONNECTING;
    }
    /** Ligacao ja em curso nao e derrubada pela segunda barreira. */
    public static boolean callInProgress(int state) {
        return state == ST_ACTIVE || state == ST_HOLDING;
    }

    public static final long BURST_WINDOW_MS = 10L * 60L * 1000L;
    public static final int BURST_MIN_CALLS = 5;
    public static final int BURST_PREFIX_LEN = 7;

    private Rules() {}

    // 2.2: servicos de emergencia nunca sao bloqueados, nem por faixa,
    // nem por modo nenhum. Protecao contra bloquear emergencia.
    private static final java.util.Set<String> EMERGENCY_SERVICES =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "190", "191", "192", "193", "194", "197", "198", "199",
                    "911", "112", "100", "180", "181"));
    public static boolean isEmergencyService(String raw) {
        if (raw == null) return false;
        String d = raw.replaceAll("[^0-9]", "");
        return EMERGENCY_SERVICES.contains(d);
    }
    /** Prefixo que alcancaria numero de emergencia nao pode ser salvo. */
    public static boolean prefixWouldBlockEmergency(String rawPrefix) {
        String pp = normalizePrefix(rawPrefix);
        if (pp.length() < 4) return true;
        for (String e : EMERGENCY_SERVICES) if (e.startsWith(pp)) return true;
        return false;
    }
    /** Internacional: + ou 00 com codigo de pais diferente de 55. */
    public static boolean isInternational(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        String d = s.replaceAll("[^0-9]", "");
        if (s.startsWith("+")) return !d.startsWith("55");
        if (d.startsWith("00")) return !d.startsWith("0055");
        return false;
    }
    /** Desconhecido insistiu: mesmo numero ja tentou na janela. */
    public static boolean insisted(String number, List<Recent> recent,
                                   long nowMs, int windowMin) {
        return insisted(number, recent, nowMs, windowMin, SOURCE_UNKNOWN);
    }
    /**
     * 3.1: registro da MESMA barreira e ligacao anterior de verdade (cada
     * barreira decide uma vez por ligacao), conta apos 1 segundo. Registro
     * da OUTRA barreira ou legado pode ser esta mesma ligacao decidida
     * segundos antes, entao so conta depois da guarda de mesma ligacao.
     */
    public static boolean insisted(String number, List<Recent> recent,
                                   long nowMs, int windowMin, int currentSource) {
        String n = normalize(number);
        if (n.isEmpty() || recent == null) return false;
        long window = Math.max(1, Math.min(10, windowMin)) * 60_000L;
        for (Recent r : recent) {
            long age = nowMs - r.atMs;
            long minAge = (currentSource != SOURCE_UNKNOWN
                    && r.source == currentSource) ? 1000L : SAME_CALL_GUARD_MS;
            if (age > minAge && age <= window && sameNumber(n, r.number)) return true;
        }
        return false;
    }
    /**
     * 2.2 aprendizado de faixa: numeros distintos bloqueados que dividem
     * os 7 primeiros digitos. Devolve o prefixo quando atinge o minimo.
     */
    public static String learnedPrefix(java.util.Collection<String> blockedNumbers,
                                       int minDistinct) {
        java.util.Map<String, java.util.Set<String>> byHead = new java.util.HashMap<>();
        for (String b : blockedNumbers) {
            String n = normalize(b);
            if (n.length() < 9) continue;
            String head = n.substring(0, 7);
            java.util.Set<String> s = byHead.get(head);
            if (s == null) { s = new java.util.HashSet<>(); byHead.put(head, s); }
            s.add(n);
        }
        String best = null; int bestCount = 0;
        for (java.util.Map.Entry<String, java.util.Set<String>> e : byHead.entrySet()) {
            if (e.getValue().size() > bestCount) {
                bestCount = e.getValue().size(); best = e.getKey();
            }
        }
        return bestCount >= minDistinct ? best : null;
    }

    /**
     * Normalize a Brazilian number to digits without country/trunk codes.
     * +55 69 0000-0437 -> 6900000437 ; 06900000437 -> 6900000437 ;
     * 0 21 69 0000-0437 (zero + codigo da operadora) -> 6900000437
     */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String d = raw.replaceAll("[^0-9]", "");
        if (d.startsWith("0055")) d = d.substring(4);
        else if (d.startsWith("55") && d.length() >= 12) d = d.substring(2);
        // Zero + codigo da operadora (2 digitos) + DDD + numero: 13 a 15
        // digitos. Cuidado com a ambiguidade de 13 digitos: 0 + DDD +
        // celular de 9 digitos tambem tem 13, ex. 0699900000001, caso real
        // de 11/12/2026. Celular de 9 digitos comeca com 9 logo apos o DDD,
        // posicao 3; nesse caso e zero de tronco, nao operadora, e so o
        // zero sai. Cortar 3 digitos comia o DDD e o numero escapava.
        if (d.startsWith("0") && d.length() == 13 && d.charAt(3) == '9') {
            d = d.substring(1);
        } else if (d.startsWith("0") && d.length() >= 13 && d.length() <= 15) {
            d = d.substring(3);
        }
        while (d.startsWith("0") && d.length() > 10) d = d.substring(1);
        // Nono digito duplicado na apresentacao: 0699900000001 e
        // +55699900000001 viram DDD + 10 digitos comecando com 99, formato
        // que nao existe no Brasil. Tira o 9 extra para casar com a agenda
        // e com as listas: 69900000001.
        if (d.length() == 12 && d.charAt(2) == '9' && d.charAt(3) == '9') {
            d = d.substring(0, 2) + d.substring(3);
        }
        return d;
    }

    /** Suffix match so whitelist entries work with or without DDD/country code. */
    public static boolean sameNumber(String a, String b) {
        String x = normalize(a), y = normalize(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        int n = Math.min(x.length(), y.length());
        // 1.4: entrada curta (sem DDD) nao libera numero de outro DDD so
        // pelo sufixo. Sem pelo menos DDD + 8 digitos, so casa se for igual.
        if (n < 10) return x.equals(y);
        return x.substring(x.length() - n).equals(y.substring(y.length() - n));
    }

    public static boolean inWhitelist(String number, Set<String> whitelist) {
        for (String w : whitelist) if (sameNumber(number, w)) return true;
        return false;
    }

    /**
     * Normalize a saved blocked prefix the same way regardless of how it was
     * typed: +55 69 00000, 06900000 and 6900000 all become 6900000.
     * The national telemarketing prefix 0303 keeps its leading zero.
     */
    public static String normalizePrefix(String raw) {
        if (raw == null) return "";
        String d = raw.replaceAll("[^0-9]", "");
        if (d.startsWith("0303")) return "0303";
        if (d.startsWith("0055")) d = d.substring(4);
        else if (d.startsWith("55") && d.length() >= 9) d = d.substring(2);
        // Zero + carrier code typed into a prefix: 0216900000 -> 6900000
        if (d.startsWith("0") && d.length() >= 11) d = d.substring(3);
        d = d.replaceFirst("^0+", "");
        return d;
    }

    public static String matchingPrefix(String number, Set<String> prefixes) {
        String n = normalize(number);
        if (n.isEmpty()) return null;
        for (String p : prefixes) {
            String pp = normalizePrefix(p);
            if (pp.isEmpty()) continue;
            if (n.startsWith(pp)) return pp;
            String bare = pp.replaceFirst("^0+", "");
            if (!bare.isEmpty() && n.startsWith(bare)) return pp;
            // Number presented without DDD (8 or 9 digits): match the local
            // part of the blocked prefix, e.g. 00000437 against 6900000.
            if (n.length() <= 9 && pp.length() >= 7) {
                String local = pp.substring(2);
                if (local.length() >= 5 && n.startsWith(local)) return pp;
            }
        }
        return null;
    }

    public static boolean inSleepWindow(int nowMin, int startMin, int endMin) {
        if (startMin == endMin) return false;
        if (startMin < endMin) return nowMin >= startMin && nowMin < endMin;
        return nowMin >= startMin || nowMin < endMin; // window crosses midnight
    }

    /**
     * Burst: many unknown numbers sharing the same leading digits in a short
     * window. Returns the prefix to auto-block, or null.
     */
    public static String burstPrefix(String number, List<Recent> recent, long nowMs) {
        String n = normalize(number);
        if (n.length() < BURST_PREFIX_LEN + 2) return null;
        String head = n.substring(0, BURST_PREFIX_LEN);
        List<String> distinct = new ArrayList<>();
        distinct.add(n);
        for (Recent r : recent) {
            if (nowMs - r.atMs > BURST_WINDOW_MS) continue;
            String rn = normalize(r.number);
            if (rn.startsWith(head) && !distinct.contains(rn)) distinct.add(rn);
        }
        return distinct.size() >= BURST_MIN_CALLS ? head : null;
    }

    public static Decision decide(String rawNumber, boolean isContact, Config cfg,
                                  Set<String> whitelist, Set<String> prefixes,
                                  List<Recent> recent, long nowMs, int nowMin) {
        return decide(rawNumber, isContact, cfg, whitelist, prefixes, recent, nowMs, nowMin,
                java.util.Collections.<String>emptySet());
    }

    public static Decision decide(String rawNumber, boolean isContact, Config cfg,
                                  Set<String> whitelist, Set<String> prefixes,
                                  List<Recent> recent, long nowMs, int nowMin,
                                  Set<String> emergency) {
        return decide(rawNumber, isContact, cfg, whitelist, prefixes, recent,
                nowMs, nowMin, emergency, SOURCE_UNKNOWN);
    }

    public static Decision decide(String rawNumber, boolean isContact, Config cfg,
                                  Set<String> whitelist, Set<String> prefixes,
                                  List<Recent> recent, long nowMs, int nowMin,
                                  Set<String> emergency, int currentSource) {
        String n = normalize(rawNumber);
        if (isEmergencyService(rawNumber)) {
            return new Decision(Action.ALLOW, "número de emergência, nunca bloqueado", null);
        }
        if (!cfg.enabled) return new Decision(Action.ALLOW, "proteção desligada", null);
        // Emergencia sempre toca: modo recados, sono e faixa bloqueada nao seguram.
        if (!n.isEmpty() && inWhitelist(n, emergency)) {
            return new Decision(Action.ALLOW, "lista de emergência", null);
        }
        if (n.isEmpty()) {
            // Private / withheld number
            if (!cfg.blockHidden && !cfg.recadosEnabled && !cfg.contactsOnly
                    && !(cfg.quietEnabled
                         && inSleepWindow(nowMin, cfg.quietStartMin, cfg.quietEndMin))) {
                return new Decision(Action.ALLOW,
                        "número oculto liberado na configuração", null);
            }
            if (cfg.contactsOnly) return new Decision(Action.REJECT,
                    "modo só contatos, número oculto", null);
            if (cfg.totalProtection) return new Decision(Action.REJECT,
                    "proteção total, número oculto", null);
            if (cfg.recadosEnabled) return new Decision(Action.REJECT, "modo recados, número oculto", null);
            return block(cfg, "número oculto", null);
        }
        if (cfg.recadosEnabled && cfg.recadosAll) {
            // Rejeitar (nunca silenciar) para a ligacao cair na caixa postal da operadora.
            return new Decision(Action.REJECT,
                    isContact ? "modo recados, contato bloqueado" : "modo recados, todas bloqueadas", null);
        }
        // 2.2 modo so contatos: lista branca nao toca, so contato salvo
        // e emergencia (emergencia ja passou acima). Faixa continua valendo.
        if (cfg.contactsOnly && !isContact) {
            String cp = matchingPrefix(n, prefixes);
            if (cp != null) return new Decision(Action.REJECT, "prefixo bloqueado " + cp, null);
            return new Decision(Action.REJECT, "modo só contatos, fora da agenda", null);
        }
        if (inWhitelist(n, whitelist)) return new Decision(Action.ALLOW, "lista branca", null);
        // Faixa bloqueada rejeita sempre: nunca silencia, nunca mostra a tela
        // de chamada, nem se o numero estiver salvo na agenda. Silenciar
        // deixava a tela aparecer e o aparelho vibrar e virar chamada
        // perdida, que foi o defeito visto em 11/12/2026. So emergencia e
        // lista branca, checadas acima, vencem a faixa.
        String p = matchingPrefix(n, prefixes);
        if (p != null) return new Decision(Action.REJECT, "prefixo bloqueado " + p, null);
        if (isContact) return new Decision(Action.ALLOW, "contato salvo", null);
        // 2.2 internacional desconhecido, quando ligado. Contato salvo e
        // lista branca ja passaram, faixa bloqueada ja caiu acima.
        if (cfg.blockInternational && isInternational(rawNumber)) {
            return new Decision(Action.REJECT, "internacional fora da agenda", null);
        }
        // 2.2 insistencia: desconhecido que liga de novo na janela passa,
        // para entrega e emergencia nao ficarem de fora. Nao libera faixa
        // bloqueada nem modo recados, que ja decidiram acima.
        if (cfg.repeatPassEnabled && insisted(n, recent, nowMs, cfg.repeatWindowMin, currentSource)) {
            return new Decision(Action.ALLOW,
                    "insistiu em " + cfg.repeatWindowMin + " minutos, liberado", null);
        }
        // 2.2 madrugada: desconhecido nao toca, contato e lista branca ja
        // passaram acima.
        if (cfg.quietEnabled && inSleepWindow(nowMin, cfg.quietStartMin, cfg.quietEndMin)) {
            return new Decision(Action.REJECT, "madrugada, só contato salvo toca", null);
        }
        // Protecao total vence modo silenciar, sono e rajada: desconhecido
        // fora da agenda e das listas e rejeitado na hora. Caso real
        // 11/12/2026, 16:17: 0699900000001, celular desconhecido fora das
        // faixas bloqueadas, mostrou a tela de chamada tocando.
        String burst = burstPrefix(n, recent, nowMs);
        if (burst != null) return new Decision(Action.REJECT,
                "rajada detectada, faixa " + burst + " bloqueada", burst);

        if (cfg.totalProtection) return new Decision(Action.REJECT,
                "proteção total, fora da agenda e das listas", null);
        if (cfg.recadosEnabled) {
            return new Decision(Action.REJECT, "modo recados, fora da agenda", null);
        }

        if (cfg.sleepEnabled && inSleepWindow(nowMin, cfg.sleepStartMin, cfg.sleepEndMin)) {
            return new Decision(Action.REJECT, "horário de sono, so contatos", null);
        }
        return block(cfg, "número fora da agenda", null);
    }

    /**
     * O texto de uma notificacao cita algum numero bloqueado recente?
     * Casa pelos ultimos 8 digitos, entao a apresentacao com zero de
     * tronco (069900000002), com +55 ou so o numero local casa com o
     * bloqueado normalizado (69900000002). Caso real 15/12/2026: rajada
     * 08:22 a 08:25, o numero ligou 3 vezes e a notificacao de chamada
     * perdida escapou no meio da rajada.
     */
    public static boolean notificationMatchesBlocked(String text,
                                                     java.util.Collection<String> blocked) {
        if (text == null || text.isEmpty() || blocked == null) return false;
        String digits = text.replaceAll("[^0-9]", "");
        if (digits.length() < 8) return false;
        for (String b : blocked) {
            String n = normalize(b);
            if (n.length() < 8) continue;
            String tail = n.substring(n.length() - 8);
            if (digits.contains(tail)) return true;
        }
        return false;
    }

    private static Decision block(Config cfg, String reason, String autoPrefix) {
        return new Decision(cfg.rejectUnknown ? Action.REJECT : Action.SILENCE, reason, autoPrefix);
    }
}
