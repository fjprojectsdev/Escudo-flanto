package br.flanto.escudo;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** All persistent state in SharedPreferences. Nothing leaves the phone. */
public final class Store {
    private static final String PREFS = "escudo";
    private final SharedPreferences sp;

    public Store(Context c) {
        // 1.5: preferencias no armazenamento protegido do aparelho, para o
        // servico de triagem funcionar mesmo antes do primeiro desbloqueio
        // apos reiniciar (direct boot). Migra uma vez o que ja existia.
        Context de = c.createDeviceProtectedStorageContext();
        sp = de.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean("deMigrated15", false)) {
            boolean readOld = false;
            try {
                SharedPreferences old = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                Map<String, ?> all = old.getAll();
                readOld = true;
                if (all != null && !all.isEmpty()) {
                    SharedPreferences.Editor e = sp.edit();
                    for (Map.Entry<String, ?> en : all.entrySet()) {
                        Object v = en.getValue();
                        if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
                        else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
                        else if (v instanceof Long) e.putLong(en.getKey(), (Long) v);
                        else if (v instanceof Float) e.putFloat(en.getKey(), (Float) v);
                        else if (v instanceof String) e.putString(en.getKey(), (String) v);
                        else if (v instanceof Set) {
                            Set<String> s = new HashSet<>();
                            for (Object o : (Set<?>) v) s.add(String.valueOf(o));
                            e.putStringSet(en.getKey(), s);
                        }
                    }
                    e.commit();
                }
            } catch (Throwable ignored) {
                // Antes do desbloqueio o armazenamento antigo nao abre.
                // Nesse caso vale o padrao seguro: protecao total ligada.
                // Nao marca migrado, para tentar de novo apos desbloquear.
            }
            if (readOld) sp.edit().putBoolean("deMigrated15", true).commit();
        }
    }

    public Rules.Config config() {
        Rules.Config cfg = new Rules.Config();
        cfg.enabled = sp.getBoolean("enabled", true);
        cfg.rejectUnknown = sp.getBoolean("reject", true);
        cfg.sleepEnabled = sp.getBoolean("sleep", false);
        cfg.sleepStartMin = sp.getInt("sleepStart", 8 * 60);
        cfg.sleepEndMin = sp.getInt("sleepEnd", 16 * 60);
        cfg.recadosEnabled = sp.getBoolean("recados", false);
        cfg.recadosAll = sp.getBoolean("recadosAll", true);
        // 1.4: protecao total ligada por padrao, inclusive para quem ja
        // tinha o app e estava no modo "so silenciar".
        cfg.totalProtection = sp.getBoolean("totalProtection", true);
        cfg.autoLearnPrefixes = sp.getBoolean("autoLearn", true);
        cfg.repeatPassEnabled = sp.getBoolean("repeatPass", false);
        cfg.repeatWindowMin = sp.getInt("repeatWindowMin", 5);
        cfg.quietEnabled = sp.getBoolean("quiet", false);
        cfg.quietStartMin = sp.getInt("quietStart", 23 * 60);
        cfg.quietEndMin = sp.getInt("quietEnd", 7 * 60);
        cfg.blockHidden = sp.getBoolean("blockHidden", true);
        cfg.blockInternational = sp.getBoolean("blockInternational", false);
        cfg.contactsOnly = sp.getBoolean("contactsOnly", false);
        cfg.vibrateOnBlock = sp.getBoolean("vibrateOnBlock", false);
        return cfg;
    }

    public void saveConfig(Rules.Config cfg) {
        sp.edit()
            .putBoolean("enabled", cfg.enabled)
            .putBoolean("reject", cfg.rejectUnknown)
            .putBoolean("sleep", cfg.sleepEnabled)
            .putInt("sleepStart", cfg.sleepStartMin)
            .putInt("sleepEnd", cfg.sleepEndMin)
            .putBoolean("recados", cfg.recadosEnabled)
            .putBoolean("recadosAll", cfg.recadosAll)
            .putBoolean("totalProtection", cfg.totalProtection)
            .putBoolean("autoLearn", cfg.autoLearnPrefixes)
            .putBoolean("repeatPass", cfg.repeatPassEnabled)
            .putInt("repeatWindowMin", cfg.repeatWindowMin)
            .putBoolean("quiet", cfg.quietEnabled)
            .putInt("quietStart", cfg.quietStartMin)
            .putInt("quietEnd", cfg.quietEndMin)
            .putBoolean("blockHidden", cfg.blockHidden)
            .putBoolean("blockInternational", cfg.blockInternational)
            .putBoolean("contactsOnly", cfg.contactsOnly)
            .putBoolean("vibrateOnBlock", cfg.vibrateOnBlock)
            .apply();
    }

    public Set<String> whitelist() {
        return new HashSet<>(sp.getStringSet("whitelist", new HashSet<>()));
    }

    public void addWhitelist(String number) {
        Set<String> s = whitelist(); s.add(Rules.normalize(number));
        sp.edit().putStringSet("whitelist", s).apply();
    }

    public void removeWhitelist(String number) {
        Set<String> s = whitelist(); s.remove(Rules.normalize(number));
        sp.edit().putStringSet("whitelist", s).apply();
    }

    // ---- lista de emergencia: sempre toca, mesmo no modo recados e no sono ----
    public Set<String> emergency() {
        return new HashSet<>(sp.getStringSet("emergency", new HashSet<>()));
    }

    public void addEmergency(String number) {
        Set<String> s = emergency(); s.add(Rules.normalize(number));
        sp.edit().putStringSet("emergency", s).apply();
    }

    public void removeEmergency(String number) {
        Set<String> s = emergency(); s.remove(Rules.normalize(number));
        sp.edit().putStringSet("emergency", s).apply();
    }

    public Set<String> prefixes() {
        Set<String> current = new HashSet<>(sp.getStringSet("prefixes", new HashSet<>()));
        // Cura da versao 2.0, repetindo a da 1.3: se a faixa salva estava vazia, diferente
        // ou digitada com zero ou +55, garante a faixa do spam que escapou
        // e o 0303, ja normalizados. Roda uma vez so, depois o usuario pode
        // remover se quiser.
        if (!sp.getBoolean("prefixHeal20", false)) {
            Set<String> healed = new HashSet<>();
            for (String x : current) {
                String n = Rules.normalizePrefix(x);
                if (!n.isEmpty()) healed.add(n);
            }
            // 2.2: nenhuma faixa de DDD embutida. Cada aparelho aprende
            // as faixas da propria regiao. So o 0303, prefixo nacional
            // de telemarketing, vem de fabrica e pode ser removido.
            healed.add("0303");
            sp.edit().putStringSet("prefixes", healed)
                    .putBoolean("prefixHeal20", true).apply();
            return healed;
        }
        return current;
    }

    public void addPrefix(String prefix) {
        String n = Rules.normalizePrefix(prefix);
        Set<String> s = prefixes(); s.add(n);
        Set<String> ignored = ignoredPrefixes(); ignored.remove(n);
        sp.edit().putStringSet("prefixes", s)
                .putStringSet("ignoredPrefixes", ignored).apply();
    }

    public void removePrefix(String prefix) {
        String n = Rules.normalizePrefix(prefix);
        Set<String> s = prefixes(); s.remove(n); s.remove(prefix);
        // Removida pela pessoa nao volta sozinha pelo aprendizado.
        Set<String> ignored = ignoredPrefixes(); ignored.add(n);
        Set<String> learned = learnedPrefixes(); learned.remove(n);
        sp.edit().putStringSet("prefixes", s)
                .putStringSet("ignoredPrefixes", ignored)
                .putStringSet("learnedPrefixes", learned).apply();
    }

    public Set<String> learnedPrefixes() {
        return new HashSet<>(sp.getStringSet("learnedPrefixes", new HashSet<>()));
    }
    public Set<String> ignoredPrefixes() {
        return new HashSet<>(sp.getStringSet("ignoredPrefixes", new HashSet<>()));
    }
    public void ignorePrefix(String prefix) {
        Set<String> ignored = ignoredPrefixes();
        ignored.add(Rules.normalizePrefix(prefix));
        sp.edit().putStringSet("ignoredPrefixes", ignored).apply();
    }
    /** Faixa aprendida neste aparelho entra na lista e fica marcada. */
    public void addLearnedPrefix(String prefix) {
        String n = Rules.normalizePrefix(prefix);
        if (n.isEmpty() || ignoredPrefixes().contains(n)) return;
        addPrefix(n);
        Set<String> learned = learnedPrefixes(); learned.add(n);
        sp.edit().putStringSet("learnedPrefixes", learned).apply();
    }

    // ---- recent unknown calls (burst detection) ----
    public List<Rules.Recent> recent() {
        List<Rules.Recent> out = new ArrayList<>();
        String raw = sp.getString("recent", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split(";")) {
            String[] kv = part.split("@");
            // 3.1: numero@quando@origem. Legado numero@quando segue lido.
            if (kv.length == 2 || kv.length == 3) {
                try {
                    int src = kv.length == 3 ? Integer.parseInt(kv[2])
                            : Rules.SOURCE_UNKNOWN;
                    out.add(new Rules.Recent(kv[0], Long.parseLong(kv[1]), src));
                } catch (NumberFormatException ignored) {}
            }
        }
        return out;
    }

    public void addRecent(String number, long nowMs) {
        addRecent(number, nowMs, Rules.SOURCE_UNKNOWN);
    }
    /** 3.1: grava a barreira que registrou, para a insistencia nao
     *  confundir a mesma ligacao decidida duas vezes com ligacao nova. */
    public synchronized void addRecent(String number, long nowMs, int source) {
        List<Rules.Recent> list = recent();
        String n = Rules.normalize(number);
        // Mesma ligacao registrada pela outra barreira ha pouco: nao
        // duplica a entrada, so mantem a primeira.
        for (Rules.Recent r : list) {
            if (r.source != source && Rules.sameNumber(n, r.number)
                    && Math.abs(nowMs - r.atMs) <= Rules.SAME_CALL_GUARD_MS) {
                return;
            }
        }
        list.add(new Rules.Recent(n, nowMs, source));
        StringBuilder sb = new StringBuilder();
        for (Rules.Recent r : list) {
            if (nowMs - r.atMs > Rules.BURST_WINDOW_MS) continue;
            if (sb.length() > 0) sb.append(';');
            sb.append(r.number).append('@').append(r.atMs)
              .append('@').append(r.source);
        }
        sp.edit().putString("recent", sb.toString()).apply();
    }

    // ---- blocked log (for Anatel complaint) + registro agrupado para retornar ----
    public void logBlocked(String number, String reason, long nowMs) {
        logBlocked(number, "", reason, nowMs);
    }

    public void logBlocked(String number, String name, String reason, long nowMs) {
        String num = Rules.normalize(number);
        String shown = num.isEmpty() ? "número oculto" : num;
        String when = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
                .format(new Date(nowMs));
        String who = name == null || name.isEmpty() ? shown : name + " (" + shown + ")";
        String line = when + "  " + who + "  (" + reason + ")";
        String old = sp.getString("log", "");
        String joined = old == null || old.isEmpty() ? line : line + "\n" + old;
        String[] lines = joined.split("\n");
        if (lines.length > 300) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 300; i++) { if (i > 0) sb.append('\n'); sb.append(lines[i]); }
            joined = sb.toString();
        }
        sp.edit().putString("log", joined).apply();
        updateSummary(shown, name == null ? "" : name, reason, nowMs);
    }

    // Formato interno: numero|nome|quantidade|primeiraMs|ultimaMs|motivo, uma linha por numero.
    private void updateSummary(String shown, String name, String reason, long nowMs) {
        List<String[]> rows = summaryRows();
        boolean found = false;
        for (String[] r : rows) {
            if (r[0].equals(shown)) {
                r[1] = name.isEmpty() ? r[1] : name;
                r[2] = String.valueOf(Integer.parseInt(r[2]) + 1);
                r[4] = String.valueOf(nowMs);
                r[5] = reason;
                found = true;
                break;
            }
        }
        if (!found) rows.add(new String[]{shown, name, "1",
                String.valueOf(nowMs), String.valueOf(nowMs), reason});
        rows.sort((a, b) -> Long.compare(Long.parseLong(b[4]), Long.parseLong(a[4])));
        if (rows.size() > 200) rows = rows.subList(0, 200);
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(String.join("|", r));
        }
        sp.edit().putString("summary", sb.toString()).apply();
    }

    private List<String[]> summaryRows() {
        List<String[]> rows = new ArrayList<>();
        String raw = sp.getString("summary", "");
        if (raw == null || raw.isEmpty()) return rows;
        for (String line : raw.split("\n")) {
            String[] p = line.split("\\|", -1);
            if (p.length == 6) rows.add(p);
        }
        return rows;
    }

    /** Resumo legivel de quem ligou, quantas vezes e quando, para retornar depois. */
    public String summary() {
        List<String[]> rows = summaryRows();
        if (rows.isEmpty()) return "Ninguém ligou ainda com a proteção ativa.";
        SimpleDateFormat f = new SimpleDateFormat("dd/MM HH:mm", Locale.forLanguageTag("pt-BR"));
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) {
            if (sb.length() > 0) sb.append('\n');
            String who = r[1].isEmpty() ? r[0] : r[1] + " (" + r[0] + ")";
            sb.append(who).append(", ").append(r[2])
              .append("1".equals(r[2]) ? " vez" : " vezes")
              .append(", última ").append(f.format(new Date(Long.parseLong(r[4]))));
            if (!r[3].equals(r[4])) {
                sb.append(", primeira ").append(f.format(new Date(Long.parseLong(r[3]))));
            }
            sb.append(" (").append(r[5]).append(")");
        }
        return sb.toString();
    }

    public String log() {
        String l = sp.getString("log", "");
        return l == null || l.isEmpty() ? "Nenhuma ligação bloqueada ainda." : l;
    }

    public void clearLog() { sp.edit().remove("log").remove("summary").remove("attempts").apply(); }

    // ---- 2.2: registro de cada decisao, com o motivo ----
    // Formato: epochMs|numero|acao|motivo|nome. Acao: BLOQUEADA, LIBERADA
    // ou SILENCIADA. Cap de 1000, nada sai do celular.
    public static final class Attempt {
        public long atMs; public String number; public String action;
        public String reason; public String name;
    }
    private static String clean(String s) {
        return s == null ? "" : s.replace("|", " ").replace("\n", " ").trim();
    }
    public List<Attempt> attempts() {
        List<Attempt> out = new ArrayList<>();
        String raw = sp.getString("attempts", "");
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split("\\|", -1);
            if (f.length != 5) continue;
            Attempt a = new Attempt();
            try { a.atMs = Long.parseLong(f[0]); } catch (Exception e) { continue; }
            a.number = f[1]; a.action = f[2]; a.reason = f[3]; a.name = f[4];
            out.add(a);
        }
        return out;
    }
    /**
     * 3.0 unificacao de estatisticas. Causa raiz da inconsistencia antiga:
     * contadores, graficos e relatorio liam apenas "attempts" (registro de
     * decisoes criado na 2.2), enquanto Quem ligou e o registro de
     * bloqueadas vinham de "summary"/"log", acumulados desde versoes
     * anteriores. Resultado: estatistica zero com bloqueadas no resumo.
     * Correcao: uma unica origem, "attempts". Na primeira abertura da 3.0,
     * as bloqueadas antigas do resumo que ainda nao estao em "attempts"
     * sao incorporadas uma unica vez, sem duplicar as que ja existem
     * (comparacao por numero e quantidade). Depois disso, recordDecision
     * alimenta tudo e clearLog limpa tudo junto.
     */
    public synchronized void unifyStatsOnce() {
        if (sp.getBoolean("statsUnified30", false)) return;
        try {
            java.util.Map<String, Integer> inAttempts = new java.util.HashMap<>();
            List<Attempt> list = attempts();
            for (Attempt a : list) {
                if ("BLOQUEADA".equals(a.action) || "SILENCIADA".equals(a.action)) {
                    inAttempts.put(a.number,
                            inAttempts.containsKey(a.number) ? inAttempts.get(a.number) + 1 : 1);
                }
            }
            boolean changed = false;
            for (String[] r : summaryRows()) {
                int count;
                long first, last;
                try {
                    count = Integer.parseInt(r[2]);
                    first = Long.parseLong(r[3]);
                    last = Long.parseLong(r[4]);
                } catch (Exception e) { continue; }
                int have = inAttempts.containsKey(r[0]) ? inAttempts.get(r[0]) : 0;
                int missing = count - have;
                for (int i = 0; i < missing; i++) {
                    Attempt a = new Attempt();
                    // Primeira conhecida no primeiro registro faltante,
                    // ultima conhecida nos demais. Sem inventar horario fino.
                    a.atMs = (i == 0 && first != last) ? first : last;
                    a.number = r[0];
                    a.action = "BLOQUEADA";
                    a.reason = clean(r[5]);
                    a.name = clean(r[1]);
                    list.add(a);
                    changed = true;
                }
            }
            if (changed) {
                list.sort((x, y) -> Long.compare(y.atMs, x.atMs));
                if (list.size() > 1000) list = list.subList(0, 1000);
                StringBuilder sb = new StringBuilder();
                for (Attempt x : list) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(x.atMs).append('|').append(x.number).append('|')
                      .append(x.action).append('|').append(x.reason).append('|').append(x.name);
                }
                sp.edit().putString("attempts", sb.toString()).apply();
            }
        } catch (Throwable ignored) { }
        sp.edit().putBoolean("statsUnified30", true).apply();
    }
    /**
     * Grava a decisao uma vez so, mesmo com as duas barreiras decidindo a
     * mesma ligacao: mesma acao e mesmo numero em 20 segundos conta uma.
     * Bloqueada tambem alimenta o registro antigo e o aprendizado local.
     */
    public synchronized boolean recordDecision(String number, String name,
            String action, String reason, long nowMs) {
        String num = Rules.normalize(number);
        String shown = num.isEmpty() ? "número oculto" : num;
        List<Attempt> list = attempts();
        for (Attempt a : list) {
            if (a.number.equals(shown) && a.action.equals(action)
                    && Math.abs(nowMs - a.atMs) <= 20_000L) return false;
        }
        Attempt a = new Attempt();
        a.atMs = nowMs; a.number = shown; a.action = action;
        a.reason = clean(reason); a.name = clean(name);
        list.add(0, a);
        if (list.size() > 1000) list = list.subList(0, 1000);
        StringBuilder sb = new StringBuilder();
        for (Attempt x : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(x.atMs).append('|').append(x.number).append('|')
              .append(x.action).append('|').append(x.reason).append('|').append(x.name);
        }
        sp.edit().putString("attempts", sb.toString()).apply();
        if ("BLOQUEADA".equals(action) || "SILENCIADA".equals(action)) {
            logBlocked(number, name, reason, nowMs);
            learnFromAttempts(nowMs);
        }
        return true;
    }
    /**
     * Aprendizado por aparelho: 4 numeros distintos bloqueados dividindo
     * os 7 primeiros digitos em 7 dias viram faixa bloqueada local.
     * Vale para qualquer regiao, nenhuma faixa vem embutida.
     */
    private void learnFromAttempts(long nowMs) {
        if (!config().autoLearnPrefixes) return;
        List<String> recentBlocked = new ArrayList<>();
        for (Attempt a : attempts()) {
            if (nowMs - a.atMs > 7L * 24 * 3600 * 1000) continue;
            if ("BLOQUEADA".equals(a.action)) recentBlocked.add(a.number);
        }
        // Aprende uma faixa por vez, a mais forte que ainda nao existe.
        for (int guard = 0; guard < 5; guard++) {
            String head = Rules.learnedPrefix(recentBlocked, 4);
            if (head == null) return;
            if (!prefixes().contains(head) && !ignoredPrefixes().contains(head)
                    && !Rules.prefixWouldBlockEmergency(head)) {
                addLearnedPrefix(head);
                return;
            }
            recentBlocked.removeIf(n -> Rules.normalize(n).startsWith(head));
        }
    }
    /** Sugestoes do historico antigo e da importacao: prefixo, distintos, total. */
    public List<String[]> prefixSuggestions() {
        java.util.Map<String, java.util.Set<String>> distinct = new java.util.HashMap<>();
        java.util.Map<String, Integer> total = new java.util.HashMap<>();
        List<String> numbers = new ArrayList<>();
        for (String[] r : summaryRows()) {
            try {
                int c = Integer.parseInt(r[2]);
                for (int i = 0; i < c; i++) numbers.add(r[0]);
            } catch (Exception ignored) { }
        }
        String imported = sp.getString("importedNumbers", "");
        if (imported != null && !imported.isEmpty()) {
            for (String n : imported.split(",")) numbers.add(n);
        }
        for (String b : numbers) {
            String n = Rules.normalize(b);
            if (n.length() < 9) continue;
            String head = n.substring(0, 7);
            java.util.Set<String> s = distinct.get(head);
            if (s == null) { s = new java.util.HashSet<>(); distinct.put(head, s); }
            s.add(n);
            total.put(head, total.containsKey(head) ? total.get(head) + 1 : 1);
        }
        List<String[]> out = new ArrayList<>();
        for (java.util.Map.Entry<String, java.util.Set<String>> e : distinct.entrySet()) {
            String head = e.getKey();
            if (e.getValue().size() >= 4 && !prefixes().contains(head)
                    && !ignoredPrefixes().contains(head)
                    && !Rules.prefixWouldBlockEmergency(head)) {
                out.add(new String[]{head, String.valueOf(e.getValue().size()),
                        String.valueOf(total.get(head))});
            }
        }
        out.sort((x, y) -> Integer.compare(
                Integer.parseInt(y[1]), Integer.parseInt(x[1])));
        return out;
    }
    public void saveImportedNumbers(List<String> numbers, long nowMs) {
        StringBuilder sb = new StringBuilder();
        for (String n : numbers) {
            String x = Rules.normalize(n);
            if (x.length() < 9) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(x);
            if (sb.length() > 20000) break;
        }
        sp.edit().putString("importedNumbers", sb.toString())
                .putLong("importedAtMs", nowMs).apply();
    }
    public long importedAtMs() { return sp.getLong("importedAtMs", 0); }

    private static boolean sameDay(long a, long b) {
        java.util.Calendar x = java.util.Calendar.getInstance();
        java.util.Calendar y = java.util.Calendar.getInstance();
        x.setTimeInMillis(a); y.setTimeInMillis(b);
        return x.get(java.util.Calendar.YEAR) == y.get(java.util.Calendar.YEAR)
                && x.get(java.util.Calendar.DAY_OF_YEAR)
                   == y.get(java.util.Calendar.DAY_OF_YEAR);
    }
    /** Relatorio do dia e estatistica da central, so dentro do app. */
    public String reportText(long nowMs) {
        List<Attempt> list = attempts();
        int blockedToday = 0, allowedToday = 0, blockedTotal = 0;
        java.util.Map<String, Integer> byHeadToday = new java.util.HashMap<>();
        java.util.Map<String, Integer> byHead = new java.util.HashMap<>();
        int[] byHour = new int[24];
        long lastBlocked = 0;
        for (Attempt a : list) {
            boolean blocked = "BLOQUEADA".equals(a.action)
                    || "SILENCIADA".equals(a.action);
            if (sameDay(a.atMs, nowMs)) {
                if (blocked) blockedToday++; else allowedToday++;
            }
            if (blocked) {
                blockedTotal++;
                if (a.atMs > lastBlocked) lastBlocked = a.atMs;
                String n = Rules.normalize(a.number);
                if (n.length() >= 7) {
                    String head = n.substring(0, 7);
                    byHead.put(head, byHead.containsKey(head) ? byHead.get(head) + 1 : 1);
                    if (sameDay(a.atMs, nowMs)) {
                        byHeadToday.put(head, byHeadToday.containsKey(head)
                                ? byHeadToday.get(head) + 1 : 1);
                    }
                }
                java.util.Calendar c = java.util.Calendar.getInstance();
                c.setTimeInMillis(a.atMs);
                byHour[c.get(java.util.Calendar.HOUR_OF_DAY)]++;
            }
        }
        String topHead = null; int topCount = 0;
        for (java.util.Map.Entry<String, Integer> e : byHead.entrySet()) {
            if (e.getValue() > topCount) { topCount = e.getValue(); topHead = e.getKey(); }
        }
        int peakHour = -1, peakCount = 0;
        for (int h = 0; h < 24; h++) {
            if (byHour[h] > peakCount) { peakCount = byHour[h]; peakHour = h; }
        }
        SimpleDateFormat tf = new SimpleDateFormat("HH:mm",
                Locale.forLanguageTag("pt-BR"));
        StringBuilder sb = new StringBuilder();
        sb.append("Hoje: ").append(blockedToday).append(" bloqueada(s), ")
          .append(allowedToday).append(" liberada(s).\n");
        sb.append("No total registrado: ").append(blockedTotal)
          .append(" bloqueada(s).\n");
        sb.append("Última tentativa bloqueada: ")
          .append(lastBlocked == 0 ? "nenhuma ainda"
                  : tf.format(new Date(lastBlocked))
                    + (sameDay(lastBlocked, nowMs) ? " de hoje" : ""))
          .append(".\n");
        if (topHead != null) {
            sb.append("Faixa que mais tenta neste aparelho: ").append(topHead)
              .append(", ").append(topCount).append(" vez(es).\n");
        }
        if (peakHour >= 0) {
            sb.append("Horário de pico das tentativas: por volta das ")
              .append(String.format(Locale.US, "%02d:00", peakHour))
              .append(", ").append(peakCount).append(" no total.\n");
        }
        if (!byHeadToday.isEmpty()) {
            sb.append("Bloqueadas de hoje por faixa:");
            List<java.util.Map.Entry<String, Integer>> rows =
                    new ArrayList<>(byHeadToday.entrySet());
            rows.sort((x, y) -> Integer.compare(y.getValue(), x.getValue()));
            for (java.util.Map.Entry<String, Integer> e : rows) {
                sb.append("\n  ").append(e.getKey()).append(": ").append(e.getValue());
            }
        }
        return sb.toString();
    }
    /** Contadores para a tela inicial: hoje bloqueadas, hoje liberadas, total. */
    public int[] todayCounts(long nowMs) {
        int bt = 0, at = 0, total = 0;
        for (Attempt a : attempts()) {
            boolean blocked = "BLOQUEADA".equals(a.action)
                    || "SILENCIADA".equals(a.action);
            if (blocked) total++;
            if (sameDay(a.atMs, nowMs)) { if (blocked) bt++; else at++; }
        }
        return new int[]{bt, at, total};
    }
    public long lastBlockedMs() {
        long last = 0;
        for (Attempt a : attempts()) {
            if (("BLOQUEADA".equals(a.action) || "SILENCIADA".equals(a.action))
                    && a.atMs > last) last = a.atMs;
        }
        return last;
    }
    /** Bloqueadas por periodo do dia, para o grafico simples. */
    public int[] blockedByPeriod() {
        int[] periods = new int[4];
        for (Attempt a : attempts()) {
            if (!"BLOQUEADA".equals(a.action) && !"SILENCIADA".equals(a.action)) continue;
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(a.atMs);
            periods[c.get(java.util.Calendar.HOUR_OF_DAY) / 6]++;
        }
        return periods;
    }
    /** Faixas que mais tentam: pares faixa e quantidade, maior primeiro. */
    public List<String[]> topHeads(int limit) {
        java.util.Map<String, Integer> byHead = new java.util.HashMap<>();
        for (Attempt a : attempts()) {
            if (!"BLOQUEADA".equals(a.action) && !"SILENCIADA".equals(a.action)) continue;
            String n = Rules.normalize(a.number);
            if (n.length() < 7) continue;
            String head = n.substring(0, 7);
            byHead.put(head, byHead.containsKey(head) ? byHead.get(head) + 1 : 1);
        }
        List<String[]> out = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : byHead.entrySet()) {
            out.add(new String[]{e.getKey(), String.valueOf(e.getValue())});
        }
        out.sort((x, y) -> Integer.compare(
                Integer.parseInt(y[1]), Integer.parseInt(x[1])));
        return out.size() > limit ? out.subList(0, limit) : out;
    }
    public String historyText(String filter, int limit) {
        String f = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        SimpleDateFormat df = new SimpleDateFormat("dd/MM HH:mm",
                Locale.forLanguageTag("pt-BR"));
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Attempt a : attempts()) {
            String line = df.format(new Date(a.atMs)) + "  " + a.number
                    + (a.name.isEmpty() ? "" : " (" + a.name + ")")
                    + "  " + a.action + ", " + a.reason;
            if (!f.isEmpty() && !line.toLowerCase(Locale.ROOT).contains(f)) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(line);
            if (++shown >= limit) break;
        }
        return sb.length() == 0
                ? "Nada no histórico com esse filtro." : sb.toString();
    }
    /** Backup das regras em texto, para copiar e restaurar sem reinstalar. */
    public String exportRules() {
        Rules.Config c = config();
        StringBuilder sb = new StringBuilder("ESCUDO-FLANTO-REGRAS-2.2\n");
        sb.append("enabled=").append(c.enabled).append('\n');
        sb.append("totalProtection=").append(c.totalProtection).append('\n');
        sb.append("rejectUnknown=").append(c.rejectUnknown).append('\n');
        sb.append("autoLearn=").append(c.autoLearnPrefixes).append('\n');
        sb.append("repeatPass=").append(c.repeatPassEnabled).append('\n');
        sb.append("repeatWindowMin=").append(c.repeatWindowMin).append('\n');
        sb.append("quiet=").append(c.quietEnabled).append('\n');
        sb.append("quietStart=").append(c.quietStartMin).append('\n');
        sb.append("quietEnd=").append(c.quietEndMin).append('\n');
        sb.append("blockHidden=").append(c.blockHidden).append('\n');
        sb.append("blockInternational=").append(c.blockInternational).append('\n');
        sb.append("contactsOnly=").append(c.contactsOnly).append('\n');
        sb.append("vibrateOnBlock=").append(c.vibrateOnBlock).append('\n');
        sb.append("sleep=").append(c.sleepEnabled).append('\n');
        sb.append("sleepStart=").append(c.sleepStartMin).append('\n');
        sb.append("sleepEnd=").append(c.sleepEndMin).append('\n');
        sb.append("prefixes=").append(joinSet(prefixes())).append('\n');
        sb.append("whitelist=").append(joinSet(whitelist())).append('\n');
        sb.append("emergency=").append(joinSet(emergency())).append('\n');
        return sb.toString();
    }
    private static String joinSet(Set<String> s) {
        List<String> l = new ArrayList<>(s);
        java.util.Collections.sort(l);
        return String.join(",", l);
    }
    public boolean importRules(String text) {
        if (text == null || !text.contains("ESCUDO-FLANTO-REGRAS")) return false;
        Rules.Config c = config();
        Set<String> newPrefixes = null, newWhite = null, newEmerg = null;
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "enabled": c.enabled = Boolean.parseBoolean(v); break;
                    case "totalProtection": c.totalProtection = Boolean.parseBoolean(v); break;
                    case "rejectUnknown": c.rejectUnknown = Boolean.parseBoolean(v); break;
                    case "autoLearn": c.autoLearnPrefixes = Boolean.parseBoolean(v); break;
                    case "repeatPass": c.repeatPassEnabled = Boolean.parseBoolean(v); break;
                    case "repeatWindowMin": c.repeatWindowMin = Integer.parseInt(v); break;
                    case "quiet": c.quietEnabled = Boolean.parseBoolean(v); break;
                    case "quietStart": c.quietStartMin = Integer.parseInt(v); break;
                    case "quietEnd": c.quietEndMin = Integer.parseInt(v); break;
                    case "blockHidden": c.blockHidden = Boolean.parseBoolean(v); break;
                    case "blockInternational": c.blockInternational = Boolean.parseBoolean(v); break;
                    case "contactsOnly": c.contactsOnly = Boolean.parseBoolean(v); break;
                    case "vibrateOnBlock": c.vibrateOnBlock = Boolean.parseBoolean(v); break;
                    case "sleep": c.sleepEnabled = Boolean.parseBoolean(v); break;
                    case "sleepStart": c.sleepStartMin = Integer.parseInt(v); break;
                    case "sleepEnd": c.sleepEndMin = Integer.parseInt(v); break;
                    case "prefixes": newPrefixes = parseSet(v, true); break;
                    case "whitelist": newWhite = parseSet(v, false); break;
                    case "emergency": newEmerg = parseSet(v, false); break;
                    default: break;
                }
            } catch (Exception ignored) { }
        }
        saveConfig(c);
        SharedPreferences.Editor e = sp.edit();
        if (newPrefixes != null) e.putStringSet("prefixes", newPrefixes)
                .putBoolean("prefixHeal20", true);
        if (newWhite != null) e.putStringSet("whitelist", newWhite);
        if (newEmerg != null) e.putStringSet("emergency", newEmerg);
        e.apply();
        return true;
    }
    private static Set<String> parseSet(String v, boolean prefix) {
        Set<String> out = new HashSet<>();
        if (v.isEmpty()) return out;
        for (String x : v.split(",")) {
            String n = prefix ? Rules.normalizePrefix(x) : Rules.normalize(x);
            if (!n.isEmpty() && !(prefix && Rules.prefixWouldBlockEmergency(n))) out.add(n);
        }
        return out;
    }

    // ---- diagnostico da ultima triagem (1.5) ----
    // Gravado em duas etapas: primeiro a prova de que o Android chamou o
    // servico, antes de qualquer decisao; depois a decisao e o tempo.
    // Assim, se a tela de chamada aparecer, o print mostra se o servico
    // foi chamado ou nao, sem depender de memoria.
    public void saveServiceBound(long atMs) {
        // 1.6: apply, nunca commit. Segurar o Telecom esperando disco
        // atrasa a triagem e o discador pode mostrar a tela de chamada.
        sp.edit().putLong("diagBoundAtMs", atMs).apply();
    }

    public void saveDiagStart(String raw, String normalized, String direction,
                              String handleScheme, long atMs) {
        saveDiagStart(raw, normalized, direction, handleScheme, atMs, -1);
    }

    public void saveDiagStart(String raw, String normalized, String direction,
                              String handleScheme, long atMs, long processAgeMs) {
        sp.edit()
            .putString("diagRaw", raw == null ? "" : raw)
            .putString("diagNormalized", normalized == null ? "" : normalized)
            .putString("diagDirection", direction == null ? "" : direction)
            .putString("diagHandleScheme", handleScheme == null ? "" : handleScheme)
            .putString("diagAction", "SERVIÇO CHAMADO, decisão ainda não gravada")
            .putString("diagReason", "")
            .putString("diagError", "")
            .putLong("diagCalledAtMs", atMs)
            .putLong("diagAtMs", atMs)
            .putLong("diagResponseMs", -1)
            .putLong("diagProcessAgeMs", processAgeMs)
            .putLong("diagCount", sp.getLong("diagCount", 0) + 1)
            .apply();
    }

    public void saveDiag(String raw, String normalized, String action, String reason,
                         long atMs, long responseMs) {
        saveDiag(raw, normalized, action, reason, atMs, responseMs, "");
    }

    public void saveDiag(String raw, String normalized, String action, String reason,
                         long atMs, long responseMs, String error) {
        // commit, nao apply: se o sistema matar o processo logo apos a
        // ligacao, o diagnostico nao pode se perder.
        sp.edit()
            .putString("diagRaw", raw == null ? "" : raw)
            .putString("diagNormalized", normalized == null ? "" : normalized)
            .putString("diagAction", action == null ? "" : action)
            .putString("diagReason", reason == null ? "" : reason)
            .putString("diagError", error == null ? "" : error)
            .putLong("diagAtMs", atMs)
            .putLong("diagResponseMs", responseMs)
            .commit();
    }

    private static String processAgeText(long ageMs) {
        if (ageMs < 0) return "não gravada";
        if (ageMs < 60_000) return (ageMs / 1000) + " segundos, processo frio, "
                + "o Android tinha acabado de acordar o Escudo";
        return (ageMs / 60_000) + " minutos, processo já acordado";
    }

    private static String fmtTime(long at) {
        if (at == 0) return "nunca registrado";
        return new SimpleDateFormat("dd/MM/yyyy HH:mm:ss",
                Locale.forLanguageTag("pt-BR")).format(new Date(at));
    }


    // ---- diagnostico do telefone padrao (2.0) ----
    public void saveInCallDiag(String raw, String action, String reason, long atMs) {
        saveInCallDiag(raw, action, reason, atMs, "", -1);
    }
    /** 3.1: direcao e estado da ligacao na segunda barreira. */
    public void saveInCallDiag(String raw, String action, String reason, long atMs,
                               String direction, int state) {
        sp.edit()
            .putString("inCallRaw", raw == null ? "" : raw)
            .putString("inCallAction", action == null ? "" : action)
            .putString("inCallReason", reason == null ? "" : reason)
            .putString("inCallDirection", direction == null ? "" : direction)
            .putInt("inCallState", state)
            .putLong("inCallAtMs", atMs)
            .putLong("inCallCount", sp.getLong("inCallCount", 0) + 1)
            .apply();
    }

    // ---- diagnostico da limpeza de notificacao (3.1) ----
    // Ultima notificacao de chamada vista pelo ouvinte: pacote, categoria
    // e o que a limpeza fez. Sem texto nem numero guardado.
    public void saveNotifDiag(String pkg, String category, String outcome, long atMs) {
        sp.edit()
            .putString("notifPkg", pkg == null ? "" : pkg)
            .putString("notifCategory", category == null ? "" : category)
            .putString("notifOutcome", outcome == null ? "" : outcome)
            .putLong("notifAtMs", atMs)
            .putLong("notifSeen", sp.getLong("notifSeen", 0) + 1)
            .putLong("notifCancelled", sp.getLong("notifCancelled", 0)
                    + (outcome != null && outcome.startsWith("cancelada") ? 1 : 0))
            .apply();
    }
    public String notifDiagText() {
        long at = sp.getLong("notifAtMs", 0);
        if (at == 0) {
            return "Limpeza de notificação de chamada perdida: ouvinte nunca "
                + "viu notificação de chamada. Se uma perdida de spam ficar "
                + "na tela, o acesso a notificações está desligado ou o "
                + "ouvinte está morto no aparelho.";
        }
        return "Limpeza de notificação de chamada perdida:\n"
            + "Última notificação de chamada vista: " + fmtTime(at) + "\n"
            + "Pacote que postou: " + sp.getString("notifPkg", "") + "\n"
            + "Categoria: " + sp.getString("notifCategory", "") + "\n"
            + "O que a limpeza fez: " + sp.getString("notifOutcome", "") + "\n"
            + "Notificações de chamada vistas: " + sp.getLong("notifSeen", 0)
            + ", canceladas pela limpeza: " + sp.getLong("notifCancelled", 0);
    }

    public String inCallDiagText() {
        long at = sp.getLong("inCallAtMs", 0);
        if (at == 0) {
            return "Telefone padrão chamado pelo Android: NÃO, nenhuma vez registrada.\n"
                + "Se uma ligação mostrar a tela do fabricante, o Escudo ainda "
                + "não é o app de telefone padrão. Ative no passo 1.";
        }
        return "Telefone padrão chamado pelo Android: SIM\n"
            + "Última ligação entregue ao telefone do Escudo: " + fmtTime(at) + "\n"
            + "Número: " + sp.getString("inCallRaw", "") + "\n"
            + "Direção informada pelo Android: "
            + sp.getString("inCallDirection", "") + "\n"
            + "Estado da ligação ao chegar: " + sp.getInt("inCallState", -1) + "\n"
            + "Decisão: " + sp.getString("inCallAction", "")
            + " (" + sp.getString("inCallReason", "") + ")\n"
            + "Total de ligações entregues ao telefone do Escudo: "
            + sp.getLong("inCallCount", 0);
    }

    public String diagText() {
        long calledAt = sp.getLong("diagCalledAtMs", 0);
        long boundAt = sp.getLong("diagBoundAtMs", 0);
        long at = sp.getLong("diagAtMs", 0);
        if (calledAt == 0 && at == 0) {
            return "Serviço de triagem chamado pelo Android: NÃO, nenhuma vez registrada.\n"
                + "Se uma ligação tocar e aqui continuar assim, o Android não "
                + "chamou o Escudo: papel de triagem inativo, outro app no papel, "
                + "app parado ou bateria restringindo o app.";
        }
        long responseMs = sp.getLong("diagResponseMs", -1);
        String error = sp.getString("diagError", "");
        return "Serviço de triagem chamado pelo Android: SIM\n"
            + "Última vez que o Android conectou no serviço: " + fmtTime(boundAt) + "\n"
            + "Última ligação entregue ao serviço: " + fmtTime(calledAt == 0 ? at : calledAt) + "\n"
            + "Número como o Android entregou: " + sp.getString("diagRaw", "") + "\n"
            + "Número normalizado: " + sp.getString("diagNormalized", "") + "\n"
            + "Direção informada pelo Android: " + sp.getString("diagDirection", "") + "\n"
            + "Tipo do identificador: " + sp.getString("diagHandleScheme", "") + "\n"
            + "Decisão: " + sp.getString("diagAction", "")
            + " (" + sp.getString("diagReason", "") + ")\n"
            + "Tempo de resposta ao Android: "
            + (responseMs < 0 ? "não gravado, resposta pode ter falhado"
                              : responseMs + " ms (limite do Android: 5000 ms)") + "\n"
            + "Erro na triagem: " + (error == null || error.isEmpty() ? "nenhum" : error) + "\n"
            + "Idade do processo do Escudo na ligação: "
            + processAgeText(sp.getLong("diagProcessAgeMs", -1)) + "\n"
            + (responseMs > 1000
                ? "ATENÇÃO: resposta lenta. Acima de 1 segundo o Android pode "
                  + "mostrar a tela de chamada antes da rejeição. Libere a "
                  + "bateria sem restrição.\n" : "") + ""
            + "Total de ligações entregues ao serviço: " + sp.getLong("diagCount", 0);
    }
}
