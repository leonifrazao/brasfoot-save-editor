package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import br.com.saveeditor.brasfoot.util.CompetitionIdentity;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Properties;

/** Runtime overrides used by the game's original transfer, payment and fixture code. */
public final class CareerRuleHooks {
    private static volatile Rules active;
    private static volatile boolean installed;

    private CareerRuleHooks() {}

    public static void configure(Class<?> holder, String career, Properties values) throws NoSuchFieldException {
        active = new Rules(field(holder, "SR"), career, values);
    }

    public static boolean installed() { return installed; }

    public static void markInstalled() { installed = true; }

    public static boolean blockTransfer(Object player, Object destination, boolean returningLoan) {
        if (returningLoan || player == null || destination == null) return false;
        Rules rules = active;
        if (rules == null || !rules.blockAi) return false;
        return blockClubs(CompetitionIdentity.call(player, "fg"), destination);
    }

    public static boolean blockClubs(Object source, Object destination) {
        Rules rules = active;
        if (rules == null || !rules.blockAi || source == null || destination == null || source == destination) return false;
        Object root = rules.root();
        if (root == null || !Boolean.FALSE.equals(CompetitionIdentity.call(source, "jZ"))
                || !Boolean.FALSE.equals(CompetitionIdentity.call(destination, "jZ"))) return false;
        Object clubs = read(root, "aj");
        if (!(clubs instanceof List<?>)) return false;
        boolean foundSource = false;
        boolean foundDestination = false;
        for (Object club : (List<?>) clubs) {
            foundSource |= club == source;
            foundDestination |= club == destination;
            if (foundSource && foundDestination) return true;
        }
        return false;
    }

    public static Object filterTransfer(Object player, Object destination) {
        return blockTransfer(player, destination, false) ? null : player;
    }

    public static int leaguePrize(int original, Object competition, int zeroBasedPosition) {
        return prize(original, competition, "position", zeroBasedPosition + 1);
    }

    public static int roundPrize(int original, Object round) {
        Rules rules = active;
        if (rules == null || !rules.prizes) return original;
        Object stage = CompetitionIdentity.call(round, "zT");
        Object competition = CompetitionIdentity.call(stage, "yT");
        return prize(original, competition, "round", CompetitionIdentity.number(round, "zU"));
    }

    private static int prize(int original, Object competition, String category, int event) {
        Rules rules = active;
        if (rules == null || !rules.prizes || competition == null || event <= 0 || rules.root() == null) return original;
        String key = "prize." + category + "." + CompetitionIdentity.of(competition) + "." + event;
        String value = rules.values.getProperty(key);
        return value == null ? original : Integer.parseInt(value);
    }

    public static boolean finalLegs(boolean original, Object stage, List<?> teams) {
        Rules rules = active;
        if (!original || rules == null || !rules.singleFinal || teams == null || teams.size() != 2
                || rules.root() == null) return original;
        Object competition = CompetitionIdentity.call(stage, "yT");
        return CompetitionIdentity.number(competition, "b") != 2
                || !Boolean.parseBoolean(rules.values.getProperty("singleFinal." + CompetitionIdentity.of(competition)));
    }

    private static Object read(Object target, String name) {
        try {
            return field(target.getClass(), name).get(target);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static final class Rules {
        private final Field root;
        private final String career;
        private final Properties values;
        private final boolean blockAi;
        private final boolean singleFinal;
        private final boolean prizes;

        Rules(Field root, String career, Properties profile) {
            this.root = root;
            this.career = career;
            values = new Properties();
            values.putAll(profile);
            blockAi = Boolean.parseBoolean(values.getProperty("blockAi"));
            singleFinal = values.stringPropertyNames().stream().anyMatch(key -> key.startsWith("singleFinal."));
            prizes = values.stringPropertyNames().stream().anyMatch(key -> key.startsWith("prize."));
        }

        private Object root() {
            try {
                Object value = root.get(null);
                return value != null && career.equals(read(value, "bj")) ? value : null;
            } catch (IllegalAccessException ignored) {
                return null;
            }
        }
    }
}
