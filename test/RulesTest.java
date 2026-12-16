package br.flanto.escudo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RulesTest {
    static int passed = 0, failed = 0;
    static void check(String name, Object got, Object want) {
        if (String.valueOf(got).equals(String.valueOf(want))) { passed++; }
        else { failed++; System.out.println("FALHOU " + name + ": got=" + got + " want=" + want); }
    }

    public static void main(String[] args) {
        Rules.Config cfg = new Rules.Config();
        Set<String> white = new HashSet<>(); white.add("69911112222");
        Set<String> prefixes = new HashSet<>(); prefixes.add("6900000"); prefixes.add("0303");
        List<Rules.Recent> none = new ArrayList<>();
        long now = 1_000_000_000L;

        check("normalize +55", Rules.normalize("+55 69 90000-0009"), "69900000009");
        check("normalize tronco", Rules.normalize("06900000445"), "6900000445");
        check("contato toca", Rules.decide("69900000009", true, cfg, white, prefixes, none, now, 600).action, Rules.Action.ALLOW);
        check("lista branca toca", Rules.decide("+5569911112222", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.ALLOW);
        check("prefixo dos prints rejeita", Rules.decide("06900000498", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.REJECT);
        // Caso real 11/12/2026: 06900000437 tocou e virou chamada perdida
        // mesmo com prefixo 6900000 bloqueado. Todas as variacoes rejeitam.
        check("normalize numero que escapou", Rules.normalize("06900000437"), "6900000437");
        check("normalize numero que escapou +55", Rules.normalize("+55 69 0000-0437"), "6900000437");
        check("normalize numero que escapou operadora", Rules.normalize("0216900000437"), "6900000437");
        for (String v : new String[]{"06900000437", "0 69 0000 0437", "6900000437",
                "+556900000437", "+55 69 0000-0437", "00556900000437", "0216900000437"}) {
            Rules.Decision dv = Rules.decide(v, false, cfg, white, prefixes, none, now, 600);
            check("numero que escapou rejeita " + v, dv.action, Rules.Action.REJECT);
            check("numero que escapou motivo prefixo " + v, dv.reason, "prefixo bloqueado 6900000");
            check("numero que escapou casa prefixo " + v, Rules.matchingPrefix(v, prefixes), "6900000");
        }
        check("0303 rejeita", Rules.decide("03031234567", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.REJECT);
        check("desconhecido rejeita", Rules.decide("69900000009", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.REJECT);
        check("oculto rejeita", Rules.decide("", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.REJECT);

        cfg.rejectUnknown = false; cfg.totalProtection = false;
        check("modo silencio", Rules.decide("69900000009", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.SILENCE);
        cfg.rejectUnknown = true; cfg.totalProtection = true;
        cfg.enabled = false;
        check("desligado deixa tocar", Rules.decide("6900000445", false, cfg, white, prefixes, none, now, 600).action, Rules.Action.ALLOW);
        cfg.enabled = true;

        // Rajada: 4 recentes parecidos + atual = 5 distintos
        List<Rules.Recent> recent = new ArrayList<>();
        for (int i = 0; i < 4; i++) recent.add(new Rules.Recent("693333100" + i, now - 60_000));
        Rules.Decision burst = Rules.decide("6933331999", false, cfg, new HashSet<>(), new HashSet<>(), recent, now, 600);
        check("rajada rejeita", burst.action, Rules.Action.REJECT);
        check("rajada cria prefixo", burst.autoPrefix, "6933331");
        // Rajada velha nao conta
        List<Rules.Recent> old = new ArrayList<>();
        for (int i = 0; i < 4; i++) old.add(new Rules.Recent("693333100" + i, now - 60L * 60_000));
        check("rajada velha sem prefixo", Rules.decide("6933331999", false, cfg, new HashSet<>(), new HashSet<>(), old, now, 600).autoPrefix, null);

        // Sono
        check("sono dentro", Rules.inSleepWindow(10 * 60, 8 * 60, 16 * 60), true);
        check("sono fora", Rules.inSleepWindow(20 * 60, 8 * 60, 16 * 60), false);
        check("sono virando meia-noite dentro", Rules.inSleepWindow(2 * 60, 22 * 60, 6 * 60), true);
        check("sono virando meia-noite fora", Rules.inSleepWindow(12 * 60, 22 * 60, 6 * 60), false);
        cfg.sleepEnabled = true; cfg.rejectUnknown = false;
        check("sono rejeita mesmo no modo silencio",
            Rules.decide("69900000009", false, cfg, white, prefixes, none, now, 10 * 60).action, Rules.Action.REJECT);
        check("sono contato toca",
            Rules.decide("69900000009", true, cfg, white, prefixes, none, now, 10 * 60).action, Rules.Action.ALLOW);

        // Modo Recados
        Rules.Config rec = new Rules.Config();
        rec.recadosEnabled = true; rec.recadosAll = true; rec.rejectUnknown = false;
        Set<String> emerg = new HashSet<>(); emerg.add("69922223333");
        check("recados todas bloqueia contato",
            Rules.decide("69900000009", true, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.REJECT);
        check("recados todas bloqueia lista branca",
            Rules.decide("69911112222", false, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.REJECT);
        check("recados emergencia toca",
            Rules.decide("+5569922223333", false, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.ALLOW);
        check("recados oculto rejeita",
            Rules.decide("", false, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.REJECT);
        rec.recadosAll = false;
        check("recados fora da agenda contato toca",
            Rules.decide("69900000009", true, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.ALLOW);
        check("recados fora da agenda desconhecido rejeita mesmo no silencio",
            Rules.decide("69900000009", false, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.REJECT);
        check("recados fora da agenda lista branca toca",
            Rules.decide("69911112222", false, rec, white, prefixes, none, now, 600, emerg).action, Rules.Action.ALLOW);
        // Emergencia vence sono e faixa bloqueada, mesmo sem recados
        Rules.Config sleepCfg = new Rules.Config();
        sleepCfg.sleepEnabled = true;
        check("emergencia toca no sono",
            Rules.decide("69922223333", false, sleepCfg, white, prefixes, none, now, 10 * 60, emerg).action, Rules.Action.ALLOW);
        Set<String> emergPrefix = new HashSet<>(); emergPrefix.add("6900000445");
        check("emergencia vence faixa bloqueada",
            Rules.decide("06900000445", false, new Rules.Config(), white, prefixes, none, now, 600, emergPrefix).action, Rules.Action.ALLOW);
        check("sono contato continua tocando sem recados",
            Rules.decide("69900000009", true, sleepCfg, white, prefixes, none, now, 10 * 60, emerg).action, Rules.Action.ALLOW);

        // ---- 1.3: faixa bloqueada nunca silencia, nunca toca ----
        Rules.Config silenceCfg = new Rules.Config();
        silenceCfg.rejectUnknown = false; silenceCfg.totalProtection = false;
        for (String v : new String[]{"06900000437", "6900000437", "+556900000437",
                "0216900000437", "0156900000437", "0316900000437", "0416900000437",
                "+5506900000437", "005506900000437", "00000437"}) {
            check("1.3 faixa rejeita mesmo no silencio " + v,
                Rules.decide(v, false, silenceCfg, white, prefixes, none, now, 600).action,
                Rules.Action.REJECT);
        }
        check("1.3 faixa rejeita mesmo salvo na agenda",
            Rules.decide("06900000437", true, silenceCfg, white, prefixes, none, now, 600).action,
            Rules.Action.REJECT);
        check("1.3 0303 rejeita mesmo no silencio",
            Rules.decide("03031234567", false, silenceCfg, white, prefixes, none, now, 600).action,
            Rules.Action.REJECT);
        // Faixa salva digitada de outro jeito continua casando
        for (String saved : new String[]{"6900000", "06900000", "+556900000",
                "+55 69 00000", "0 69 0000 0"}) {
            Set<String> one = new HashSet<>(); one.add(saved);
            check("1.3 faixa salva " + saved + " casa 06900000437",
                Rules.matchingPrefix("06900000437", one) != null, true);
            check("1.3 normalizePrefix " + saved, Rules.normalizePrefix(saved), "6900000");
        }
        check("1.3 normalizePrefix 0303", Rules.normalizePrefix("0303"), "0303");
        // Sono e recados nao liberam a faixa
        Rules.Config sleepSilence = new Rules.Config();
        sleepSilence.sleepEnabled = true; sleepSilence.rejectUnknown = false; sleepSilence.totalProtection = false;
        check("1.3 faixa no sono rejeita",
            Rules.decide("06900000437", false, sleepSilence, white, prefixes, none, now, 10*60).action,
            Rules.Action.REJECT);
        Rules.Config recSilence = new Rules.Config();
        recSilence.recadosEnabled = true; recSilence.recadosAll = false; recSilence.rejectUnknown = false; recSilence.totalProtection = false;
        check("1.3 faixa no recados rejeita",
            Rules.decide("06900000437", false, recSilence, white, prefixes, none, now, 600).action,
            Rules.Action.REJECT);
        // Rajada tambem rejeita mesmo no silencio
        check("1.3 rajada rejeita mesmo no silencio",
            Rules.decide("6933331999", false, silenceCfg, new HashSet<>(), new HashSet<>(), recent, now, 600).action,
            Rules.Action.REJECT);
        // Desconhecido fora de faixa continua respeitando o modo silencio
        check("1.3 desconhecido fora de faixa silencia no modo silencio",
            Rules.decide("69900000009", false, silenceCfg, white, prefixes, none, now, 600).action,
            Rules.Action.SILENCE);


        // ---- 1.4: protecao total, caso real 0699900000001 as 16:17 ----
        Rules.Config total = new Rules.Config(); // total ligada por padrao
        total.rejectUnknown = false; // mesmo vindo do modo so silenciar
        for (String v : new String[]{"0699900000001", "69900000001",
                "+5569900000001", "+55699900000001", "02169900000001"}) {
            Rules.Decision dv = Rules.decide(v, false, total, white, prefixes, none, now, 600, emerg);
            check("1.4 desconhecido rejeita " + v, dv.action, Rules.Action.REJECT);
            check("1.4 motivo protecao total " + v, dv.reason,
                    "proteção total, fora da agenda e das listas");
        }
        check("1.4 normalize numero novo", Rules.normalize("0699900000001"), "69900000001");
        check("1.4 normalize numero novo +55", Rules.normalize("+55699900000001"), "69900000001");
        check("1.4 contato toca na protecao total",
            Rules.decide("69900000001", true, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);
        check("1.4 lista branca toca na protecao total",
            Rules.decide("69911112222", false, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);
        check("1.4 emergencia toca na protecao total",
            Rules.decide("69922223333", false, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);
        check("1.4 oculto rejeita na protecao total",
            Rules.decide("", false, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.REJECT);
        check("1.4 faixa continua rejeitando",
            Rules.decide("06900000437", false, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.REJECT);
        // Entrada curta na lista branca nao libera outro DDD pelo sufixo
        Set<String> shortWhite = new HashSet<>(); shortWhite.add("900000001");
        check("1.4 lista branca sem DDD nao libera",
            Rules.decide("0699900000001", false, total, shortWhite, prefixes, none, now, 600, emerg).action,
            Rules.Action.REJECT);
        check("1.4 sameNumber exige DDD",
            Rules.sameNumber("69900000001", "900000001"), false);
        check("1.4 sameNumber com DDD casa",
            Rules.sameNumber("+5569900000001", "0699900000001"), true);
        // Desligar a protecao total volta ao comportamento antigo
        total.totalProtection = false;
        check("1.4 sem protecao total volta a silenciar",
            Rules.decide("0699900000001", false, total, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.SILENCE);

        // ---- 1.5: caso real 06900000607 as 16:37, tela apareceu ----
        Rules.Config total15 = new Rules.Config();
        total15.rejectUnknown = false;
        for (String v : new String[]{"06900000607", "6900000607", "+556900000607",
                "0216900000607", "00000607"}) {
            Rules.Decision dv = Rules.decide(v, false, total15, white, prefixes, none, now, 600, emerg);
            check("1.5 numero que escapou rejeita " + v, dv.action, Rules.Action.REJECT);
            check("1.5 motivo prefixo " + v, dv.reason, "prefixo bloqueado 6900000");
        }
        check("1.5 normalize numero que escapou",
            Rules.normalize("06900000607"), "6900000607");
        // Os tres numeros reais juntos, fora da agenda e das listas
        for (String v : new String[]{"06900000607", "0699900000001", "06900000437"}) {
            check("1.5 tres reais rejeitam " + v,
                Rules.decide(v, false, total15, white, prefixes, none, now, 600, emerg).action,
                Rules.Action.REJECT);
        }

        // ---- 1.6: caso real 06900000618 em 12/12/2026, 12:53 ----
        // Registro marcou bloqueada e a tela apareceu: regra certa,
        // falha de tempo de resposta. Todas as variacoes rejeitam.
        for (String v : new String[]{"06900000618", "6900000618",
                "+556900000618", "0216900000618", "00000618"}) {
            Rules.Decision dv = Rules.decide(v, false, total15, white, prefixes, none, now, 600, emerg);
            check("1.6 numero que escapou rejeita " + v, dv.action, Rules.Action.REJECT);
            check("1.6 motivo prefixo " + v, dv.reason, "prefixo bloqueado 6900000");
        }
        check("1.6 normalize numero que escapou",
            Rules.normalize("06900000618"), "6900000618");


        // ---- 2.0: print de 12/12/2026, 14:10, chamadas perdidas ----
        for (String v : new String[]{"06900000449", "06900000444",
                "06900000436", "6900000449", "+556900000449",
                "0216900000449", "00000449"}) {
            Rules.Decision dv = Rules.decide(v, false, total15, white, prefixes, none, now, 600, emerg);
            check("2.0 spam do print rejeita " + v, dv.action, Rules.Action.REJECT);
            check("2.0 motivo prefixo " + v, dv.reason, "prefixo bloqueado 6900000");
        }
        // Contato e emergencia continuam tocando na 2.0
        check("2.0 contato toca",
            Rules.decide("69900000001", true, total15, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);
        check("2.0 emergencia toca",
            Rules.decide("69922223333", false, total15, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);

        // ---- 2.1: rajada 15/12/2026, 069900000002 escapou como perdida ----
        check("2.1 normalize tronco celular", Rules.normalize("069900000002"), "69900000002");
        check("2.1 normalize +55 celular", Rules.normalize("+55 69 90000-0002"), "69900000002");
        check("2.1 normalize operadora celular", Rules.normalize("02169900000002"), "69900000002");
        for (String v : new String[]{"069900000002", "69900000002",
                "+5569900000002", "02169900000002", "900000002"}) {
            check("2.1 numero da rajada rejeita " + v,
                Rules.decide(v, false, total15, white, prefixes, none, now, 600, emerg).action,
                Rules.Action.REJECT);
        }
        // Notificacao de perdida casa com o bloqueado em qualquer formato,
        // mesmo no meio de uma lista grande de bloqueados da rajada.
        java.util.List<String> rajada = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) rajada.add("6998800" + (1000 + i));
        rajada.add("69900000002");
        check("2.1 notificacao tronco casa",
            Rules.notificationMatchesBlocked("069900000002 Chamada perdida", rajada), true);
        check("2.1 notificacao formatada casa",
            Rules.notificationMatchesBlocked("Chamada perdida (69) 90000-0002", rajada), true);
        check("2.1 notificacao +55 casa",
            Rules.notificationMatchesBlocked("+55 69 90000-0002", rajada), true);
        check("2.1 notificacao de outro numero nao casa",
            Rules.notificationMatchesBlocked("0699911112222 Chamada perdida", rajada), false);
        check("2.1 notificacao sem numero nao casa",
            Rules.notificationMatchesBlocked("Chamada perdida", rajada), false);
        check("2.1 lista vazia nao casa",
            Rules.notificationMatchesBlocked("069900000002", new java.util.ArrayList<>()), false);

        // ---- 2.2: aprendizado local, sem faixa fixa de regiao ----
        // Faixa de outra regiao qualquer aprende do mesmo jeito.
        java.util.List<String> outraRegiao = new ArrayList<>();
        for (int i = 0; i < 5; i++) outraRegiao.add("113333100" + i);
        check("2.2 aprende faixa de outra regiao",
            Rules.learnedPrefix(outraRegiao, 4), "1133331");
        java.util.List<String> poucos = new ArrayList<>();
        poucos.add("1133331001"); poucos.add("1133331002");
        check("2.2 poucos numeros nao viram faixa",
            Rules.learnedPrefix(poucos, 4), null);
        java.util.List<String> mesmoNumero = new ArrayList<>();
        for (int i = 0; i < 6; i++) mesmoNumero.add("1133331001");
        check("2.2 mesmo numero repetido nao vira faixa",
            Rules.learnedPrefix(mesmoNumero, 4), null);

        // Insistencia: segunda ligacao na janela passa, faixa nao libera
        Rules.Config rep = new Rules.Config();
        rep.repeatPassEnabled = true; rep.repeatWindowMin = 5;
        List<Rules.Recent> insistiu = new ArrayList<>();
        insistiu.add(new Rules.Recent("69900003333", now - 60_000,
                Rules.SOURCE_SCREENING));
        check("2.2 insistiu passa",
            Rules.decide("69900003333", false, rep, white, prefixes, insistiu, now, 600,
                emerg, Rules.SOURCE_SCREENING).action,
            Rules.Action.ALLOW);
        List<Rules.Recent> insistiuVelho = new ArrayList<>();
        insistiuVelho.add(new Rules.Recent("69900003333", now - 10 * 60_000));
        check("2.2 insistencia velha nao passa",
            Rules.decide("69900003333", false, rep, white, prefixes, insistiuVelho, now, 600).action,
            Rules.Action.REJECT);
        List<Rules.Recent> insistiuFaixa = new ArrayList<>();
        insistiuFaixa.add(new Rules.Recent("6900000445", now - 60_000));
        check("2.2 insistencia nao libera faixa bloqueada",
            Rules.decide("06900000445", false, rep, white, prefixes, insistiuFaixa, now, 600).action,
            Rules.Action.REJECT);
        rep.repeatPassEnabled = false;
        check("2.2 insistencia desligada nao passa",
            Rules.decide("69900003333", false, rep, white, prefixes, insistiu, now, 600).action,
            Rules.Action.REJECT);

        // Madrugada: desconhecido cai, contato toca
        Rules.Config quiet = new Rules.Config();
        quiet.quietEnabled = true; quiet.totalProtection = false;
        check("2.2 madrugada desconhecido cai",
            Rules.decide("69900004444", false, quiet, white, prefixes, none, now, 2 * 60).action,
            Rules.Action.REJECT);
        check("2.2 madrugada contato toca",
            Rules.decide("69900004444", true, quiet, white, prefixes, none, now, 2 * 60).action,
            Rules.Action.ALLOW);
        check("2.2 fora da madrugada nao cai por ela",
            Rules.decide("69900004444", false, quiet, white, prefixes, none, now, 12 * 60).reason,
            "número fora da agenda");

        // Oculto configuravel
        Rules.Config hidden = new Rules.Config();
        hidden.blockHidden = false;
        check("2.2 oculto liberado na configuracao",
            Rules.decide("", false, hidden, white, prefixes, none, now, 600).action,
            Rules.Action.ALLOW);
        hidden.blockHidden = true;
        check("2.2 oculto bloqueado por padrao",
            Rules.decide("", false, hidden, white, prefixes, none, now, 600).action,
            Rules.Action.REJECT);

        // Internacional desconhecido
        Rules.Config intl = new Rules.Config();
        intl.blockInternational = true; intl.totalProtection = false;
        check("2.2 internacional desconhecido cai",
            Rules.decide("+14155550123", false, intl, white, prefixes, none, now, 600).action,
            Rules.Action.REJECT);
        check("2.2 internacional contato toca",
            Rules.decide("+14155550123", true, intl, white, prefixes, none, now, 600).action,
            Rules.Action.ALLOW);
        check("2.2 +55 nao e internacional", Rules.isInternational("+5569990001111"), false);
        check("2.2 00 outro pais e internacional", Rules.isInternational("0014155550123"), true);

        // So contatos: lista branca nao toca, contato e emergencia tocam
        Rules.Config only = new Rules.Config();
        only.contactsOnly = true;
        check("2.2 so contatos segura lista branca",
            Rules.decide("69911112222", false, only, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.REJECT);
        check("2.2 so contatos contato toca",
            Rules.decide("69900001111", true, only, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);
        check("2.2 so contatos emergencia toca",
            Rules.decide("69922223333", false, only, white, prefixes, none, now, 600, emerg).action,
            Rules.Action.ALLOW);

        // Emergencia nunca bloqueada, faixa perigosa recusada
        Rules.Config hard = new Rules.Config();
        hard.contactsOnly = true; hard.recadosEnabled = true; hard.recadosAll = true;
        check("2.2 190 nunca bloqueado",
            Rules.decide("190", false, hard, white, prefixes, none, now, 600).action,
            Rules.Action.ALLOW);
        check("2.2 192 nunca bloqueado",
            Rules.decide("192", false, hard, white, prefixes, none, now, 600).action,
            Rules.Action.ALLOW);
        check("2.2 faixa curta recusada", Rules.prefixWouldBlockEmergency("19"), true);
        check("2.2 faixa normal aceita", Rules.prefixWouldBlockEmergency("6900000"), false);

        // ---- 3.1: notificacao tardia, segunda barreira, duplicidade ----
        // Caso 16/12/2026: prefixo bloqueado, notificacao com zero de
        // tronco casa com o bloqueado normalizado.
        check("3.1 notificacao tardia casa numero bloqueado",
            Rules.notificationMatchesBlocked(
                "Gerenciamento de chamadas 069900000003 Chamada perdida",
                java.util.Collections.singletonList("69900000003")), true);
        check("3.1 notificacao de outro numero nao casa",
            Rules.notificationMatchesBlocked(
                "069900000003 Chamada perdida",
                java.util.Collections.singletonList("69900001111")), false);
        // Direcao manda: saida e saida, entrada e entrada.
        check("3.1 direcao saida nao e recebida",
            Rules.treatAsIncoming(Rules.DIR_OUTGOING, Rules.ST_RINGING), false);
        check("3.1 direcao entrada estado estranho e recebida",
            Rules.treatAsIncoming(Rules.DIR_INCOMING, 99), true);
        check("3.1 direcao desconhecida discando e saida",
            Rules.treatAsIncoming(Rules.DIR_UNKNOWN, Rules.ST_DIALING), false);
        check("3.1 direcao desconhecida conectando e saida",
            Rules.treatAsIncoming(Rules.DIR_UNKNOWN, Rules.ST_CONNECTING), false);
        check("3.1 direcao e estado desconhecidos e recebida",
            Rules.treatAsIncoming(Rules.DIR_UNKNOWN, 99), true);
        check("3.1 em curso nao derruba", Rules.callInProgress(Rules.ST_ACTIVE), true);
        check("3.1 tocando nao esta em curso",
            Rules.callInProgress(Rules.ST_RINGING), false);
        // Estado desconhecido, nao contato: regra rejeita.
        Rules.Config total31 = new Rules.Config();
        check("3.1 estado desconhecido nao contato rejeita",
            Rules.treatAsIncoming(Rules.DIR_UNKNOWN, 99)
                && Rules.decide("69900000003", false, total31, white,
                    java.util.Collections.singleton("6990000"), none, now, 600,
                    emerg, Rules.SOURCE_INCALL).action == Rules.Action.REJECT,
            true);
        check("3.1 estado desconhecido contato toca",
            Rules.decide("69900001111", true, total31, white, prefixes, none,
                now, 600, emerg, Rules.SOURCE_INCALL).action,
            Rules.Action.ALLOW);
        // Duplicidade entre barreiras nao vira insistencia.
        Rules.Config rep31 = new Rules.Config();
        rep31.repeatPassEnabled = true; rep31.repeatWindowMin = 5;
        List<Rules.Recent> outraBarreira = new ArrayList<>();
        outraBarreira.add(new Rules.Recent("69900003333", now - 5_000,
                Rules.SOURCE_SCREENING));
        check("3.1 registro da outra barreira nao libera",
            Rules.decide("69900003333", false, rep31, white, prefixes,
                outraBarreira, now, 600, emerg, Rules.SOURCE_INCALL).action,
            Rules.Action.REJECT);
        List<Rules.Recent> outraBarreiraVelha = new ArrayList<>();
        outraBarreiraVelha.add(new Rules.Recent("69900003333", now - 120_000,
                Rules.SOURCE_SCREENING));
        check("3.1 insistencia real apos guarda passa",
            Rules.decide("69900003333", false, rep31, white, prefixes,
                outraBarreiraVelha, now, 600, emerg, Rules.SOURCE_INCALL).action,
            Rules.Action.ALLOW);
        List<Rules.Recent> legado = new ArrayList<>();
        legado.add(new Rules.Recent("69900003333", now - 30_000));
        check("3.1 registro legado recente nao libera",
            Rules.decide("69900003333", false, rep31, white, prefixes,
                legado, now, 600, emerg, Rules.SOURCE_INCALL).action,
            Rules.Action.REJECT);

        System.out.println("passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }
}
