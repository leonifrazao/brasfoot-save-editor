package br.com.saveeditor.brasfoot.util;

import java.util.Objects;

/** Options supported by the standard national league scheduler. */
public final class SeasonCompetitionFormat {
    public static final int NO_PLAYOFF = 0;
    public static final int OVERALL = 1;
    public static final int PER_GROUP = 2;
    public static final int BEST_THIRDS = 3;

    private final int groups;
    private final int qualification;
    private final int qualifiers;
    private final int turns;
    private final int returnLegs;
    private final boolean thirdPlace;

    public SeasonCompetitionFormat(int groups, int qualification, int qualifiers, int turns, int returnLegs,
                                   boolean thirdPlace) {
        if (groups < 1 || groups > 32 || qualification < NO_PLAYOFF || qualification > BEST_THIRDS
                || qualifiers < 0 || qualifiers > 128 || turns < 0 || turns > 4 || returnLegs < 0 || returnLegs > 127) {
            throw new IllegalArgumentException("Fórmula de competição inválida.");
        }
        this.groups = groups;
        this.qualification = qualification;
        this.qualifiers = qualifiers;
        this.turns = turns;
        this.returnLegs = returnLegs;
        this.thirdPlace = thirdPlace;
    }

    public int groups() { return groups; }
    public int qualification() { return qualification; }
    public int qualifiers() { return qualifiers; }
    public int turns() { return turns; }
    public int returnLegs() { return returnLegs; }
    public boolean thirdPlace() { return thirdPlace; }

    public int playoffSize() {
        switch (qualification) {
            case OVERALL: return qualifiers;
            case PER_GROUP: return groups * qualifiers;
            case BEST_THIRDS: return groups * 2 + groups * 2 / 3;
            default: return 0;
        }
    }

    public int playoffRounds() { return playoffSize() > 1 ? Integer.numberOfTrailingZeros(playoffSize()) : 0; }

    public boolean[] legs() {
        boolean[] rounds = new boolean[7];
        for (int index = 0; index < rounds.length; index++) rounds[index] = (returnLegs & (1 << index)) != 0;
        return rounds;
    }

    public int[] supportedTurns(int clubs) {
        int groupSize = clubs / groups;
        if (groupSize == 26 || groupSize == 28 || groupSize == 30 || groupSize == 36) return new int[]{1};
        if (groups == 1) {
            if (groupSize == 8) return new int[]{4};
            if (groupSize == 10) return new int[]{2, 3, 4};
            if (groupSize == 12 || groupSize == 14) return new int[]{2, 3};
        }
        return new int[]{2};
    }

    public int actualTurns(int clubs) {
        int[] supported = supportedTurns(clubs);
        if (turns != 0) {
            for (int value : supported) if (value == turns) return value;
            throw new IllegalArgumentException("O motor usa outra quantidade de turnos para esse tamanho de grupo.");
        }
        if (groups == 1 && (clubs == 10 || clubs == 12 || clubs == 14)) return supported[supported.length - 1];
        return supported[0];
    }

    public int tableDates(int clubs) { return (clubs / groups - 1) * actualTurns(clubs); }

    public int playoffDates() {
        int rounds = playoffRounds();
        return rounds + Integer.bitCount(returnLegs & ((1 << rounds) - 1));
    }

    public String description() {
        String name = groups == 1 ? "Pontos corridos" : groups + " grupos";
        if (playoffSize() > 0) name += " e mata-mata de " + playoffSize() + " clubes";
        if (qualification == PER_GROUP) name += " · " + qualifiers + " por grupo";
        if (qualification == OVERALL && groups > 1) name += " · classificação geral";
        if (qualification == BEST_THIRDS) name += " · melhores terceiros";
        if (turns > 0) name += " · " + turns + (turns == 1 ? " turno" : " turnos");
        if (playoffSize() > 0) name += " · " + playoffDates() + " datas eliminatórias";
        if (thirdPlace) name += " · disputa do 3º lugar";
        return name;
    }

    public void validate(int clubs, int availableDates) {
        if (clubs < 4 || clubs > 128 || clubs % groups != 0 || clubs / groups < 4 || clubs / groups % 2 != 0) {
            throw new IllegalArgumentException("Distribua de 4 a 128 clubes em grupos iguais, com uma quantidade par de pelo menos 4 por grupo.");
        }
        int playoff = playoffSize();
        if (qualification == NO_PLAYOFF && qualifiers != 0) throw new IllegalArgumentException("O formato por pontos termina na tabela.");
        if (qualification == PER_GROUP && (groups == 1 || qualifiers >= clubs / groups)) {
            throw new IllegalArgumentException("Escolha quantos clubes avançam de cada grupo.");
        }
        if (qualification == BEST_THIRDS && (qualifiers != 2 || (groups != 3 && groups != 6 && groups != 12))) {
            throw new IllegalArgumentException("O jogo classifica melhores terceiros em fórmulas com 3, 6 ou 12 grupos.");
        }
        if (qualification != NO_PLAYOFF && (playoff < 2 || playoff >= clubs || Integer.bitCount(playoff) != 1)) {
            throw new IllegalArgumentException("A chave nativa precisa ter 2, 4, 8, 16, 32 ou 64 classificados e deixar clubes fora do mata-mata.");
        }
        if (thirdPlace && playoff < 4) throw new IllegalArgumentException("A disputa do terceiro lugar precisa de semifinais.");
        int required = tableDates(clubs) + playoffDates();
        if (required > availableDates) {
            throw new IllegalArgumentException("A fórmula usa " + required + " datas. O calendário do jogo tem " + availableDates + " disponíveis.");
        }
    }

    public String encode() {
        return groups + "/" + qualification + "/" + qualifiers + "/" + turns + "/" + returnLegs + "/" + (thirdPlace ? 1 : 0);
    }

    public static SeasonCompetitionFormat parse(String encoded) {
        String[] fields = encoded.split("/", -1);
        if (fields.length != 6 || (!"1".equals(fields[5]) && !"0".equals(fields[5]))) {
            throw new IllegalArgumentException("Fórmula de competição inválida.");
        }
        return new SeasonCompetitionFormat(Integer.parseInt(fields[0]), Integer.parseInt(fields[1]),
                Integer.parseInt(fields[2]), Integer.parseInt(fields[3]), Integer.parseInt(fields[4]), "1".equals(fields[5]));
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof SeasonCompetitionFormat)) return false;
        SeasonCompetitionFormat format = (SeasonCompetitionFormat) other;
        return groups == format.groups && qualification == format.qualification && qualifiers == format.qualifiers
                && turns == format.turns && returnLegs == format.returnLegs && thirdPlace == format.thirdPlace;
    }

    @Override public int hashCode() { return Objects.hash(groups, qualification, qualifiers, turns, returnLegs, thirdPlace); }
}
