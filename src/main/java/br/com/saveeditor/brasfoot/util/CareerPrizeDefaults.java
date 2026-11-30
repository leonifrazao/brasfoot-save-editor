package br.com.saveeditor.brasfoot.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Reads the game's own payout schedule without running the payment methods. */
public final class CareerPrizeDefaults {
    private CareerPrizeDefaults() {}

    public static Properties read(Object root, String id, boolean live) throws ReflectiveOperationException {
        Object competition = CompetitionIdentity.catalog(root).get(id);
        if (competition == null) throw new IllegalStateException("A competição não foi encontrada na carreira aberta.");
        ClassLoader loader = competition.getClass().getClassLoader();
        Class<?> clubClass = loader.loadClass("best.ah");
        if (!live) initializeLanguage(loader);
        Class<?> finance = live ? realFinance(loader) : null;
        int kind = CompetitionIdentity.number(competition, "b");
        Object club = representativeClub(root, competition);
        Map<String, int[]> defaults = new LinkedHashMap<>();
        if (kind == 1 || kind == 3) tablePrizes(competition, club, clubClass, finance, kind, defaults);
        if (kind != 1) roundPrizes(competition, club, clubClass, finance, defaults);
        Properties result = new Properties();
        defaults.forEach((event, range) -> result.setProperty(event, range[0] + ":" + range[1]));
        return result;
    }

    private static void tablePrizes(Object competition, Object club, Class<?> clubClass, Class<?> finance, int kind,
                                    Map<String, int[]> defaults) throws ReflectiveOperationException {
        ClassLoader loader = clubClass.getClassLoader();
        Class<?> tables = loader.loadClass("best.aq");
        int division = CompetitionIdentity.number(competition, "ip");
        int[] values = new int[0];
        if (kind == 1) {
            int[][] divisions = (int[][]) tables.getField("sr").get(null);
            if (division >= 0 && division < divisions.length) values = divisions[division];
        } else if (division == 1) {
            values = (int[]) tables.getField("su").get(null);
        }
        int positions = tablePositions(competition);
        Method adjust = finance == null || club == null ? null : finance.getMethod("adjustLeaguePrize",
                clubClass, loader.loadClass("best.at"), int.class, int.class);
        for (int position = 0; position < positions; position++) {
            int amount = position < values.length ? values[position] : 0;
            if (adjust != null) amount = (Integer) adjust.invoke(null, club, competition, position, amount);
            include(defaults, "position.", position + 1, amount);
        }
    }

    public static int tablePositions(Object competition) {
        return CompetitionIdentity.number(CompetitionIdentity.call(competition, "yi"), "getnTimes");
    }

    private static void roundPrizes(Object competition, Object club, Class<?> clubClass, Class<?> finance,
                                    Map<String, int[]> defaults) throws ReflectiveOperationException {
        Object stages = CompetitionIdentity.call(competition, "mB");
        if (!(stages instanceof Object[])) return;
        ClassLoader loader = clubClass.getClassLoader();
        Class<?> roundClass = loader.loadClass("f.G");
        Method amount = roundClass.getDeclaredMethod("c", int.class, int.class, boolean.class);
        amount.setAccessible(true);
        Method adjust = finance == null || club == null ? null
                : finance.getMethod("adjustNationalCupPrize", roundClass, clubClass, int.class);
        for (Object stage : (Object[]) stages) {
            Object rounds = CompetitionIdentity.call(stage, "zp");
            if (!(rounds instanceof List<?>)) continue;
            Object latest = null;
            for (Object round : (List<?>) rounds) {
                if (!roundClass.isInstance(round)) continue;
                int size = CompetitionIdentity.number(round, "zU");
                int index = CompetitionIdentity.number(round, "lU");
                int kind = ((Number) field(round, "w")).intValue();
                include(defaults, "round.", size, payout(amount, adjust, round, club, kind, index));
                if (latest == null || index > CompetitionIdentity.number(latest, "lU")) latest = round;
            }
            int last = CompetitionIdentity.number(stage, "zq");
            int kind = CompetitionIdentity.number(competition, "b");
            int code = CompetitionIdentity.number(stage, "zf");
            if (kind == 2 && code == 2029 && last == 6) {
                int[] sizes = {80, 40, 32, 16, 8, 4, 2};
                for (int index = 0; index < sizes.length; index++) {
                    if (latest != null && index <= CompetitionIdentity.number(latest, "lU")) continue;
                    includeFuture(defaults, amount, adjust, roundClass, stage, club, kind, index, sizes[index]);
                }
            } else if (latest != null) {
                int index = CompetitionIdentity.number(latest, "lU");
                int size = CompetitionIdentity.number(latest, "zU");
                // A regular bracket halves the field each round until there are two finalists.
                int remaining = last - index;
                if (remaining < 1 || remaining > 8 || size != (2 << remaining)) continue;
                int category = ((Number) field(latest, "w")).intValue();
                for (int next = index + 1; next <= last; next++) {
                    size /= 2;
                    includeFuture(defaults, amount, adjust, roundClass, stage, club, category, next, size);
                }
            }
        }
    }

    private static void includeFuture(Map<String, int[]> defaults, Method amount, Method adjust, Class<?> roundClass,
                                      Object stage, Object club, int kind, int index, int size)
            throws ReflectiveOperationException {
        Object round = roundClass.getConstructor().newInstance();
        Field bracket = roundClass.getDeclaredField("aae");
        bracket.setAccessible(true);
        bracket.set(round, stage);
        roundClass.getMethod("co", int.class).invoke(round, index);
        roundClass.getMethod("fk", int.class).invoke(round, size);
        include(defaults, "round.", size, payout(amount, adjust, round, club, kind, index));
    }

    private static int payout(Method amount, Method adjust, Object round, Object club, int kind, int index)
            throws ReflectiveOperationException {
        int standard = (Integer) amount.invoke(round, kind, index, false);
        return adjust == null ? standard : (Integer) adjust.invoke(null, round, club, standard);
    }

    private static Object representativeClub(Object root, Object competition) throws ReflectiveOperationException {
        List<?> teams = list(field(CompetitionIdentity.call(competition, "yi"), "Zb"));
        if (!teams.isEmpty()) return teams.get(0);
        Object country = CompetitionIdentity.call(competition, "yg");
        if (country == null) country = CompetitionIdentity.call(competition, "iq");
        int countryId = CompetitionIdentity.number(country, "jc");
        for (Object club : list(field(root, "aj"))) {
            if (club != null && (country == null || CompetitionIdentity.number(club, "getPais") == countryId)) return club;
        }
        return null;
    }

    private static Class<?> realFinance(ClassLoader loader) {
        try {
            return loader.loadClass("components.NationalFinanceRules");
        } catch (ClassNotFoundException originalGame) {
            return null;
        }
    }

    private static void initializeLanguage(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> language = loader.loadClass("best.M");
        synchronized (language) {
            Field strings = language.getDeclaredField("gC");
            strings.setAccessible(true);
            if (strings.get(null) == null) language.getConstructor(boolean.class).newInstance(true);
        }
    }

    private static void include(Map<String, int[]> defaults, String type, int event, int amount) {
        if (event < 1) return;
        int[] range = defaults.computeIfAbsent(type + event, key -> new int[]{amount, amount});
        range[0] = Math.min(range[0], amount);
        range[1] = Math.max(range[1], amount);
    }

    private static Object field(Object target, String name) throws IllegalAccessException {
        if (target == null) return null;
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException missing) {
                // Look in the common competition and round classes.
            }
        }
        return null;
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> ? (List<?>) value : Collections.emptyList();
    }
}
