package br.com.saveeditor.brasfoot.util;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads rosters and prepares changes for the game's native season builders. */
public final class SeasonCompetitionParticipants {
    private static final int BRAZIL = 29;

    private SeasonCompetitionParticipants() {}

    public static int year(Object root) {
        return CompetitionIdentity.number(root, "op") + CompetitionIdentity.number(root, "H") - 1;
    }

    public static Object country(Object competition) {
        Object country = CompetitionIdentity.call(competition, "yg");
        return country != null ? country : CompetitionIdentity.call(competition, "iq");
    }

    public static String leagueKey(Object country) { return "league." + CompetitionIdentity.number(country, "jc"); }

    public static String cupKey(Object cup) { return "cup." + CompetitionIdentity.of(cup); }

    public static List<?> divisions(Object country) { return list(CompetitionIdentity.call(country, "eb")); }

    public static List<?> leagueClubs(Object stage) { return list(CompetitionIdentity.call(stage, "yK")); }

    public static List<?> outsideLeague(Object country) { return list(CompetitionIdentity.call(country, "ek")); }

    public static int id(Object club) { return CompetitionIdentity.number(club, "lk"); }

    public static boolean human(Object club) { return Boolean.TRUE.equals(CompetitionIdentity.call(club, "jZ")); }

    public static boolean leagueEditable(Object root, Object country, Object division) {
        Object stage = CompetitionIdentity.call(division, "yi");
        if (stage == null || leagueClubs(stage).isEmpty()) return false;
        int level = CompetitionIdentity.number(division, "ip");
        // The separate builder for the Brazilian regional fourth tier selects its entrants again later.
        return !(CompetitionIdentity.number(country, "jc") == BRAZIL && level == 4
                && Boolean.TRUE.equals(CompetitionIdentity.call(root, "bk")));
    }

    public static List<Integer> leagueSizes(Object root, Object country, Object division, boolean draft) {
        Object stage = CompetitionIdentity.call(division, "yi");
        int count = leagueClubs(stage).size();
        if (!leagueEditable(root, country, division)) return Collections.emptyList();
        List<Integer> sizes = new ArrayList<>();
        sizes.add(count);
        if (count < 16 || count > 24 || count % 2 != 0 || CompetitionIdentity.number(stage, "ze") != -1
                || numberField(stage, "Zj") > 1) return sizes;
        int slots = slots(root, 1, draft) - (Boolean.TRUE.equals(readField(stage, "pulaDuasDatas")) ? 2 : 0);
        int minimum = minimumLeagueSize(country, division, stage);
        for (int size = 16; size <= 24; size += 2) {
            if (size != count && size >= minimum && leagueRounds(size) <= slots) sizes.add(size);
        }
        Collections.sort(sizes);
        return sizes;
    }

    public static int leagueRounds(int clubs) { return 2 * (clubs - 1); }

    public static boolean leagueFormatEditable(Object root, Object country, Object division) {
        if (!leagueEditable(root, country, division)) return false;
        int code = CompetitionIdentity.number(CompetitionIdentity.call(division, "yi"), "ze");
        return code == -1 || code == 1020;
    }

    public static int leagueFormatDates(Object root, Object country, Object division, boolean draft) {
        Object higher = null;
        int level = CompetitionIdentity.number(division, "ip");
        for (Object candidate : divisions(country)) {
            if (CompetitionIdentity.number(candidate, "ip") == level - 1) higher = candidate;
        }
        int reserve = CompetitionIdentity.number(division, "getVagasSobemPeloMataMata") > 0 ? 2 : 0;
        if (CompetitionIdentity.number(division, "getnRebaixados") > CompetitionIdentity.number(division, "getRebaixadosDireto")
                || (higher != null && CompetitionIdentity.number(higher, "getnRebaixados")
                > CompetitionIdentity.number(higher, "getRebaixadosDireto"))) reserve += 2;
        return Math.max(0, slots(root, 1, draft) - reserve);
    }

    private static int minimumLeagueSize(Object country, Object division, Object stage) {
        int level = CompetitionIdentity.number(stage, "getDivisao");
        Object higher = level > 1 && level - 2 < divisions(country).size() ? divisions(country).get(level - 2) : null;
        return 1 + CompetitionIdentity.number(division, "getnRebaixados")
                + CompetitionIdentity.number(higher, "getnRebaixados");
    }

    public static Map<Integer, List<Object>> prepareLeagues(Object root, Object country, SeasonCompetitionPlan plan,
                                                             boolean draft) {
        Map<Integer, List<Object>> rosters = new LinkedHashMap<>();
        Map<Integer, Integer> targetSizes = new LinkedHashMap<>();
        Set<Integer> fixed = new LinkedHashSet<>();
        rosters.put(0, new ArrayList<>(outsideLeague(country)));
        for (Object division : divisions(country)) {
            int level = CompetitionIdentity.number(division, "ip");
            Object stage = CompetitionIdentity.call(division, "yi");
            List<?> clubs = leagueClubs(stage);
            if (!leagueEditable(root, country, division)) {
                for (Object club : clubs) fixed.add(id(club));
                continue;
            }
            rosters.put(level, new ArrayList<>(clubs));
            int size = plan.sizes().getOrDefault(level, clubs.size());
            SeasonCompetitionFormat format = plan.formats().get(level);
            if (format == null) {
                if (!leagueSizes(root, country, division, draft).contains(size)) {
                    throw new IllegalArgumentException("A divisão " + level + " não comporta " + size + " clubes no calendário do jogo.");
                }
            } else {
                if (!leagueFormatEditable(root, country, division)) {
                    throw new IllegalArgumentException("A divisão " + level + " usa uma fórmula especial do jogo.");
                }
                format.validate(size, leagueFormatDates(root, country, division, draft));
                int relegated = CompetitionIdentity.number(division, "getnRebaixados");
                if (size < minimumLeagueSize(country, division, stage) || size - format.playoffSize() < relegated) {
                    throw new IllegalArgumentException("A fórmula precisa preservar as vagas de acesso e rebaixamento da divisão " + level + ".");
                }
            }
            targetSizes.put(level, size);
        }
        if (!targetSizes.keySet().containsAll(plan.sizes().keySet()) || !targetSizes.keySet().containsAll(plan.formats().keySet())) {
            throw new IllegalArgumentException("Uma divisão do plano mudou de formato.");
        }

        Map<Integer, Object> clubs = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Object>> roster : rosters.entrySet()) {
            for (Object club : roster.getValue()) {
                if (fixed.contains(id(club)) || clubs.putIfAbsent(id(club), club) != null) {
                    throw new IllegalArgumentException("O jogo registrou um clube em mais de uma divisão.");
                }
            }
        }
        for (Map.Entry<Integer, Integer> assignment : plan.clubs().entrySet()) {
            Object club = clubs.get(assignment.getKey());
            List<Object> destination = rosters.get(assignment.getValue());
            if (club == null || destination == null) {
                throw new IllegalArgumentException("Um clube ou uma divisão do plano não está disponível na virada.");
            }
            if (assignment.getValue() == 0 && human(club)) {
                throw new IllegalArgumentException("Um clube controlado por você precisa permanecer numa divisão.");
            }
            if (destination.contains(club)) continue;
            for (List<Object> roster : rosters.values()) {
                if (roster.remove(club)) break;
            }
            destination.add(club);
        }

        List<Object> displaced = new ArrayList<>();
        for (Map.Entry<Integer, Integer> target : targetSizes.entrySet()) {
            List<Object> roster = rosters.get(target.getKey());
            for (int slot = roster.size() - 1; roster.size() > target.getValue() && slot >= 0; slot--) {
                Object club = roster.get(slot);
                if (!plan.clubs().containsKey(id(club)) && !human(club)) displaced.add(roster.remove(slot));
            }
            if (roster.size() > target.getValue()) {
                throw new IllegalArgumentException("Há mais clubes fixados na divisão " + target.getKey() + " do que vagas.");
            }
        }
        List<Object> outside = rosters.get(0);
        for (Map.Entry<Integer, Integer> target : targetSizes.entrySet()) {
            List<Object> roster = rosters.get(target.getKey());
            while (roster.size() < target.getValue()) {
                if (!displaced.isEmpty()) {
                    roster.add(displaced.remove(0));
                    continue;
                }
                Object available = null;
                for (Object club : outside) {
                    if (!plan.clubs().containsKey(id(club))) {
                        available = club;
                        break;
                    }
                }
                if (available == null) throw new IllegalArgumentException("Faltam clubes do país para completar as divisões.");
                outside.remove(available);
                roster.add(available);
            }
        }
        outside.addAll(displaced);
        return rosters;
    }

    public static boolean specialCup(Object cup) {
        return CompetitionIdentity.number(CompetitionIdentity.call(cup, "yf"), "zf") == 2029;
    }

    public static List<Integer> cupSizes(Object root, Object cup) {
        if (specialCup(cup)) return Collections.singletonList(92);
        List<Integer> sizes = new ArrayList<>();
        Object country = country(cup);
        int candidates = cupCandidates(root, country).size();
        int slots = slots(root, 2, true);
        boolean[] legs = cupLegs(country);
        for (int size = 8; size <= Math.min(128, candidates); size *= 2) {
            if (cupDates(size, legs) <= slots) sizes.add(size);
        }
        return sizes;
    }

    public static List<Object> cupCandidates(Object root, Object country) {
        int countryId = CompetitionIdentity.number(country, "jc");
        Map<Integer, Object> clubs = new LinkedHashMap<>();
        for (Object division : divisions(country)) {
            for (Object club : leagueClubs(CompetitionIdentity.call(division, "yi"))) clubs.put(id(club), club);
        }
        for (Object club : list(CompetitionIdentity.call(country, "jg"))) clubs.putIfAbsent(id(club), club);
        for (Object club : list(CompetitionIdentity.call(root, "P"))) {
            if (CompetitionIdentity.number(club, "getPais") == countryId) clubs.putIfAbsent(id(club), club);
        }
        return new ArrayList<>(clubs.values());
    }

    public static List<Object> cupEntrants(Object cup) {
        List<Object> entrants = new ArrayList<>();
        Object stage = CompetitionIdentity.call(cup, "yf");
        for (Object round : list(CompetitionIdentity.call(stage, "zp"))) {
            if (CompetitionIdentity.number(round, "lU") != 0) continue;
            for (Object match : list(CompetitionIdentity.call(round, "zW"))) {
                Object home = CompetitionIdentity.call(match, "hc");
                Object away = CompetitionIdentity.call(match, "hd");
                if (home != null) entrants.add(home);
                if (away != null) entrants.add(away);
            }
            break;
        }
        if (specialCup(cup)) entrants.addAll(cupSeeds(cup));
        return entrants;
    }

    public static List<?> cupSeeds(Object cup) { return list(readField(cup, "afU")); }

    public static List<Object> prepareCup(Object root, Object cup, List<?> nativeCandidates, boolean special, boolean[] legs,
                                          SeasonCompetitionPlan plan, boolean draft) {
        int size = plan.sizes().getOrDefault(0, 0);
        if (!plan.formats().isEmpty()) throw new IllegalArgumentException("A copa usa o sorteio eliminatório do jogo.");
        if (plan.sizes().size() > (plan.sizes().containsKey(0) ? 1 : 0)) {
            throw new IllegalArgumentException("A copa tem uma única quantidade de vagas.");
        }
        int entered = special ? 80 : size > 0 ? size : Integer.highestOneBit(Math.min(128, nativeCandidates.size()));
        if (special && size != 0 && size != 92 || !special && (entered < 8 || entered > 128 || Integer.bitCount(entered) != 1)) {
            throw new IllegalArgumentException("A quantidade escolhida não é compatível com o formato desta copa.");
        }
        if (!special && cupDates(entered, legs) > slots(root, 2, draft)) {
            throw new IllegalArgumentException("O calendário da copa não tem datas suficientes para essa chave.");
        }
        Map<Integer, Object> available = new LinkedHashMap<>();
        for (Object club : cupCandidates(root, country(cup))) available.put(id(club), club);
        Set<Integer> seeds = new LinkedHashSet<>();
        if (special) for (Object seed : cupSeeds(cup)) seeds.add(id(seed));
        Map<Integer, Object> entrants = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> choice : plan.clubs().entrySet()) {
            Object club = available.get(choice.getKey());
            if (club == null || choice.getValue() > 1) throw new IllegalArgumentException("Um clube escolhido não está disponível para a copa.");
            if (seeds.contains(choice.getKey())) {
                if (choice.getValue() == 0) throw new IllegalArgumentException("O jogo reservou uma vaga direta para um clube excluído no plano.");
            } else if (choice.getValue() == 1) {
                entrants.put(choice.getKey(), club);
            }
        }
        if (entrants.size() > entered) throw new IllegalArgumentException("Há mais clubes fixados do que vagas na copa.");
        addCupEntrants(entrants, nativeCandidates, seeds, plan.clubs(), entered);
        addCupEntrants(entrants, available.values(), seeds, plan.clubs(), entered);
        if (entrants.size() != entered) throw new IllegalArgumentException("Faltam clubes disponíveis para completar a chave da copa.");
        return new ArrayList<>(entrants.values());
    }

    private static int cupDates(int entrants, boolean[] legs) {
        int rounds = Integer.numberOfTrailingZeros(entrants);
        int dates = rounds + 1; // The standard builder schedules the first round in two legs.
        for (int phase = 1; phase < rounds && phase < legs.length; phase++) if (legs[phase]) dates++;
        return dates;
    }

    private static void addCupEntrants(Map<Integer, Object> entrants, Iterable<?> candidates, Set<Integer> seeds,
                                       Map<Integer, Integer> choices, int entered) {
        for (Object club : candidates) {
            if (entrants.size() == entered) return;
            int id = id(club);
            if (!seeds.contains(id) && choices.getOrDefault(id, 1) != 0) entrants.putIfAbsent(id, club);
        }
    }

    public static boolean[] cupLegs(Object country) {
        Object legs = readField(country, "duasVoltasMataMata");
        return legs instanceof boolean[] ? ((boolean[]) legs).clone() : new boolean[0];
    }

    private static int slots(Object root, int category, boolean draft) {
        int count = 0;
        for (Object day : list(CompetitionIdentity.call(root, "R"))) {
            if (CompetitionIdentity.number(day, "b") == category && (draft || !Boolean.TRUE.equals(CompetitionIdentity.call(day, "e")))) count++;
        }
        return count;
    }

    public static Field field(Object target, String name) throws NoSuchFieldException {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Common season fields may live in the parent game type.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object readField(Object target, String name) {
        try {
            return field(target, name).get(target);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int numberField(Object target, String name) {
        Object value = readField(target, name);
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static List<?> list(Object value) { return value instanceof List<?> ? (List<?>) value : Collections.emptyList(); }
}
