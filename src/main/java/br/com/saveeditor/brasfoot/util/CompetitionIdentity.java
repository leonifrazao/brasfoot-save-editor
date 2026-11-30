package br.com.saveeditor.brasfoot.util;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Identifies the same competition in a detached save and in a running Java 8 game. */
public final class CompetitionIdentity {
    private CompetitionIdentity() {}

    public static String of(Object competition) {
        int kind = number(competition, "b");
        Object country = call(competition, "yg");
        if (country == null) country = call(competition, "iq");
        int state = fieldNumber(call(competition, "ir"), "dr");
        return competition.getClass().getName() + "." + kind + "." + number(country, "jc")
                + "." + state + "." + (kind == 1 || kind == 3 ? number(competition, "ip") : 0)
                + "." + fieldNumber(competition, "dz");
    }

    public static Map<String, Object> catalog(Object root) {
        Map<String, Object> entries = new LinkedHashMap<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        for (String countries : new String[]{"ao", "ap"}) {
            for (Object country : list(field(root, countries))) {
                for (Object division : list(field(country, "ds"))) add(entries, seen, division);
                add(entries, seen, field(country, "hu"));
            }
        }
        for (Object day : list(field(root, "as"))) {
            for (Object competition : list(call(day, "t"))) add(entries, seen, competition);
        }
        return entries;
    }

    private static void add(Map<String, Object> entries, Set<Object> seen, Object competition) {
        if (competition == null || !seen.add(competition)) return;
        int kind = number(competition, "b");
        if (kind >= 1 && kind <= 14) entries.putIfAbsent(of(competition), competition);
    }

    private static List<?> list(Object value) {
        return value instanceof List<?> ? (List<?>) value : Collections.emptyList();
    }

    public static int number(Object target, String name) {
        Object value = call(target, name);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    public static Object call(Object target, String name) {
        if (target == null) return null;
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int fieldNumber(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static Object field(Object target, String name) {
        if (target == null) return null;
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (ReflectiveOperationException ignored) {
                // The competition's common fields live in its superclass.
            }
        }
        return null;
    }
}
