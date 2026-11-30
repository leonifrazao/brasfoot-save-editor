package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import br.com.saveeditor.brasfoot.util.CompetitionIdentity;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/** Applies the selected edition's participation plan at the native start-of-season builders. */
public final class SeasonCompetitionHooks {
    private static volatile Rules active;
    private static volatile boolean installed;
    private static final Map<String, String> participantWarnings = new ConcurrentHashMap<>();

    private SeasonCompetitionHooks() {}

    public static void configure(Class<?> holder, String career, Properties profile) throws NoSuchFieldException {
        Field root = holder.getDeclaredField("SR");
        root.setAccessible(true);
        Map<String, SeasonCompetitionPlan> plans = new HashMap<>();
        for (String key : profile.stringPropertyNames()) {
            if (key.startsWith("participants.")) {
                plans.put(key.substring("participants.".length()), SeasonCompetitionPlan.parse(profile.getProperty(key)));
            }
        }
        active = plans.isEmpty() ? null : new Rules(root, career, plans);
    }

    public static boolean installed() { return installed; }

    public static void markInstalled() { installed = true; }

    public static String warning() {
        Rules rules = active;
        Object root = rules == null ? null : rules.root();
        if (root == null) return "";
        String prefix = rules.career + "/" + SeasonCompetitionParticipants.year(root) + "/";
        List<String> warnings = new ArrayList<>();
        participantWarnings.forEach((key, message) -> { if (key.startsWith(prefix)) warnings.add(message); });
        return String.join("\n", warnings);
    }

    public static void afterLeaguePromotion(Object country) {
        Rules rules = active;
        Object root = rules == null ? null : rules.root();
        if (root == null) return;
        String key = SeasonCompetitionParticipants.leagueKey(country);
        SeasonCompetitionPlan plan = rules.participants(key, root);
        if (plan == null) return;
        try {
            commitLeagues(country, SeasonCompetitionParticipants.prepareLeagues(root, country, plan, false), plan.formats());
            report(rules, key, plan, null);
        } catch (Exception | LinkageError error) {
            report(rules, key, plan, "Participantes das ligas de " + CompetitionIdentity.call(country, "jf")
                    + ". " + error.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static void commitLeagues(Object country, Map<Integer, List<Object>> prepared,
                                      Map<Integer, SeasonCompetitionFormat> formats) throws ReflectiveOperationException {
        Map<List<Object>, List<Object>> changes = new IdentityHashMap<>();
        Map<Object, Integer> levels = new IdentityHashMap<>();
        Map<Object, Map<Field, Object>> settings = new IdentityHashMap<>();
        List<Object> outside = (List<Object>) SeasonCompetitionParticipants.outsideLeague(country);
        if (!outside.equals(prepared.get(0))) changes.put(outside, prepared.get(0));
        for (Object division : SeasonCompetitionParticipants.divisions(country)) {
            int level = CompetitionIdentity.number(division, "ip");
            List<Object> replacement = prepared.get(level);
            if (replacement == null) continue;
            Object stage = CompetitionIdentity.call(division, "yi");
            List<Object> roster = (List<Object>) SeasonCompetitionParticipants.leagueClubs(stage);
            if (!roster.equals(replacement)) changes.put(roster, replacement);
            int size = replacement.size();
            SeasonCompetitionFormat format = formats.get(level);
            if (format != null) {
                queueFormat(settings, division, stage, size, format);
            } else if (roster.size() != size) {
                queue(settings, stage, "nTimes", size);
                queue(settings, stage, "Ze", SeasonCompetitionParticipants.leagueRounds(size));
            }
        }
        prepared.forEach((level, roster) -> roster.forEach(club -> {
            if (CompetitionIdentity.number(club, "getDivisao") != level) levels.put(club, level);
        }));
        for (Map.Entry<Object, Integer> change : levels.entrySet()) queue(settings, change.getKey(), "divisao", change.getValue());
        for (List<?> roster : changes.keySet()) {
            if (!(roster instanceof ArrayList<?>)) throw new IllegalStateException("Lista de clubes desta edição não reconhecida.");
        }
        for (Map.Entry<Object, Map<Field, Object>> stage : settings.entrySet()) {
            for (Map.Entry<Field, Object> entry : stage.getValue().entrySet()) entry.getKey().set(stage.getKey(), entry.getValue());
        }
        changes.forEach((roster, replacement) -> { roster.clear(); roster.addAll(replacement); });
    }

    private static void queueFormat(Map<Object, Map<Field, Object>> settings, Object division, Object stage,
                                    int size, SeasonCompetitionFormat format) throws ReflectiveOperationException {
        if (CompetitionIdentity.number(stage, "ze") == 1020) queue(settings, division, "ZU", null);
        queue(settings, division, "decisaoTerceiroLugar", format.thirdPlace());
        queue(settings, division, "agz", false);
        queue(settings, stage, "var0", -1);
        queue(settings, stage, "Zj", format.groups() == 1 ? 0 : format.groups());
        queue(settings, stage, "jogosDentroGrupo", true);
        queue(settings, stage, "pulaDuasDatas", false);
        queue(settings, stage, "Zd", format.qualifiers());
        queue(settings, stage, "Zi", format.qualification() == SeasonCompetitionFormat.OVERALL);
        queue(settings, stage, "melhoresTerceiros", format.qualification() == SeasonCompetitionFormat.BEST_THIRDS);
        queue(settings, stage, "duasVoltasMataMata", format.legs());
        queue(settings, stage, "numeroTurnos", format.actualTurns(size));
        queue(settings, stage, "doisTurnos", format.actualTurns(size) > 1);
        queue(settings, stage, "nTimes", size);
        queue(settings, stage, "Ze", format.tableDates(size));
    }

    private static void queue(Map<Object, Map<Field, Object>> settings, Object target, String name, Object value)
            throws ReflectiveOperationException {
        Field field = SeasonCompetitionParticipants.field(target, name);
        Class<?> type = field.getType();
        if (!(type == int.class ? value instanceof Integer
                : type == boolean.class ? value instanceof Boolean : value == null || type.isInstance(value))) {
            throw new IllegalArgumentException("A fórmula não corresponde aos campos desta edição.");
        }
        settings.computeIfAbsent(target, ignored -> new LinkedHashMap<>()).put(field, value);
    }

    public static ArrayList<?> standardCupParticipants(Object cup, ArrayList<?> candidates, boolean[] legs) {
        return cupParticipants(cup, candidates, false, legs);
    }

    public static ArrayList<?> specialCupParticipants(Object cup, ArrayList<?> candidates) {
        return cupParticipants(cup, candidates, true, new boolean[0]);
    }

    private static ArrayList<?> cupParticipants(Object cup, ArrayList<?> candidates, boolean special, boolean[] legs) {
        Rules rules = active;
        Object root = rules == null ? null : rules.root();
        if (root == null) return candidates;
        String key = SeasonCompetitionParticipants.cupKey(cup);
        SeasonCompetitionPlan plan = rules.participants(key, root);
        if (plan == null) return candidates;
        try {
            ArrayList<?> changed = new ArrayList<>(SeasonCompetitionParticipants.prepareCup(root, cup, candidates, special, legs, plan, false));
            report(rules, key, plan, null);
            return changed;
        } catch (RuntimeException | LinkageError error) {
            report(rules, key, plan, CompetitionIdentity.call(cup, "getNome") + ". " + error.getMessage());
            return candidates;
        }
    }

    private static void report(Rules rules, String key, SeasonCompetitionPlan plan, String message) {
        String reportKey = rules.career + "/" + plan.year() + "/" + key;
        if (message == null) participantWarnings.remove(reportKey);
        else participantWarnings.put(reportKey, message);
    }

    private static final class Rules {
        private final Field holder;
        private final String career;
        private final Map<String, SeasonCompetitionPlan> plans;

        Rules(Field holder, String career, Map<String, SeasonCompetitionPlan> plans) {
            this.holder = holder;
            this.career = career;
            this.plans = plans;
        }

        private Object root() {
            try {
                Object root = holder.get(null);
                return root != null && career.equals(SeasonCompetitionParticipants.field(root, "bj").get(root)) ? root : null;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }

        private SeasonCompetitionPlan participants(String key, Object root) {
            SeasonCompetitionPlan plan = plans.get(key);
            return plan != null && plan.year() == SeasonCompetitionParticipants.year(root) ? plan : null;
        }
    }
}
