package br.com.saveeditor.brasfoot.util;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.StringJoiner;

/** One edition of a competition. League assignments map a club to a division (zero is outside the league). */
public final class SeasonCompetitionPlan {
    private final int year;
    private final Map<Integer, Integer> sizes;
    private final Map<Integer, Integer> clubs;
    private final Map<Integer, SeasonCompetitionFormat> formats;

    public SeasonCompetitionPlan(int year, Map<Integer, Integer> sizes, Map<Integer, Integer> clubs) {
        this(year, sizes, clubs, Collections.emptyMap());
    }

    public SeasonCompetitionPlan(int year, Map<Integer, Integer> sizes, Map<Integer, Integer> clubs,
                                 Map<Integer, SeasonCompetitionFormat> formats) {
        if (year < 1900 || year > 9999) throw new IllegalArgumentException("Ano da temporada inválido.");
        this.year = year;
        this.sizes = numbers(sizes, 128);
        this.clubs = numbers(clubs, 32);
        TreeMap<Integer, SeasonCompetitionFormat> checked = new TreeMap<>();
        formats.forEach((division, format) -> {
            if (division < 1 || format == null) throw new IllegalArgumentException("Divisão da fórmula inválida.");
            checked.put(division, format);
        });
        this.formats = Collections.unmodifiableMap(checked);
    }

    public int year() { return year; }
    public Map<Integer, Integer> sizes() { return sizes; }
    public Map<Integer, Integer> clubs() { return clubs; }
    public Map<Integer, SeasonCompetitionFormat> formats() { return formats; }
    public boolean empty() { return sizes.isEmpty() && clubs.isEmpty() && formats.isEmpty(); }

    public String encode() {
        String original = year + "|" + encode(sizes) + "|" + encode(clubs);
        if (formats.isEmpty()) return original;
        StringJoiner entries = new StringJoiner(",");
        formats.forEach((division, format) -> entries.add(division + ":" + format.encode()));
        return original + "|" + entries;
    }

    public static SeasonCompetitionPlan parse(String encoded) {
        String[] fields = encoded.split("\\|", -1);
        if (fields.length < 3 || fields.length > 4) throw new IllegalArgumentException("Plano de competição inválido.");
        Map<Integer, SeasonCompetitionFormat> formats = new TreeMap<>();
        if (fields.length == 4 && !fields[3].isEmpty()) {
            for (String entry : fields[3].split(",")) {
                String[] pair = entry.split(":", -1);
                if (pair.length != 2 || formats.put(Integer.parseInt(pair[0]), SeasonCompetitionFormat.parse(pair[1])) != null) {
                    throw new IllegalArgumentException("Fórmula de competição inválida.");
                }
            }
        }
        return new SeasonCompetitionPlan(Integer.parseInt(fields[0]), parseEntries(fields[1]), parseEntries(fields[2]), formats);
    }

    private static Map<Integer, Integer> numbers(Map<Integer, Integer> input, int maximum) {
        TreeMap<Integer, Integer> copy = new TreeMap<>();
        input.forEach((key, value) -> {
            if (key < 0 || value < 0 || value > maximum) throw new IllegalArgumentException("Participante ou quantidade inválida.");
            copy.put(key, value);
        });
        return Collections.unmodifiableMap(copy);
    }

    private static String encode(Map<Integer, Integer> values) {
        StringJoiner result = new StringJoiner(",");
        values.forEach((key, value) -> result.add(key + ":" + value));
        return result.toString();
    }

    private static Map<Integer, Integer> parseEntries(String text) {
        Map<Integer, Integer> values = new TreeMap<>();
        if (!text.isEmpty()) {
            for (String entry : text.split(",")) {
                String[] pair = entry.split(":", -1);
                if (pair.length != 2 || values.put(Integer.parseInt(pair[0]), Integer.parseInt(pair[1])) != null) {
                    throw new IllegalArgumentException("Lista de participantes inválida.");
                }
            }
        }
        return values;
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof SeasonCompetitionPlan)) return false;
        SeasonCompetitionPlan plan = (SeasonCompetitionPlan) other;
        return year == plan.year && sizes.equals(plan.sizes) && clubs.equals(plan.clubs) && formats.equals(plan.formats);
    }

    @Override public int hashCode() { return Objects.hash(year, sizes, clubs, formats); }
}
