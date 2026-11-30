package br.com.saveeditor.brasfoot.domain;

import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

public record CareerRules(boolean blockAiTransfers, Set<String> singleFinals, Map<String, Integer> prizes,
                          Map<String, SeasonCompetitionPlan> participants) {
    public CareerRules {
        singleFinals = Set.copyOf(singleFinals);
        prizes = Map.copyOf(prizes);
        participants = Map.copyOf(participants);
    }

    public CareerRules(boolean blockAiTransfers, Set<String> singleFinals, Map<String, Integer> prizes) {
        this(blockAiTransfers, singleFinals, prizes, Map.of());
    }

    public CareerRules withParticipants(String competition, SeasonCompetitionPlan plan) {
        var updated = new HashMap<>(participants);
        if (plan.empty()) updated.remove(competition);
        else updated.put(competition, plan);
        return new CareerRules(blockAiTransfers, singleFinals, prizes, updated);
    }

    public static CareerRules fromProfile(Properties fields) {
        var singles = new HashSet<String>();
        var prizes = new HashMap<String, Integer>();
        var participants = new HashMap<String, SeasonCompetitionPlan>();
        for (String key : fields.stringPropertyNames()) {
            if (key.startsWith("singleFinal.")) singles.add(key.substring("singleFinal.".length()));
            else if (key.startsWith("prize.")) prizes.put(key.substring("prize.".length()), Integer.valueOf(fields.getProperty(key)));
            else if (key.startsWith("participants.")) participants.put(key.substring("participants.".length()),
                    SeasonCompetitionPlan.parse(fields.getProperty(key)));
        }
        return new CareerRules(Boolean.parseBoolean(fields.getProperty("blockAi")), singles, prizes, participants);
    }

    public void writeTo(Properties fields) {
        fields.setProperty("blockAi", Boolean.toString(blockAiTransfers));
        singleFinals.forEach(id -> fields.setProperty("singleFinal." + id, "true"));
        prizes.forEach((id, amount) -> fields.setProperty("prize." + id, amount.toString()));
        participants.forEach((id, plan) -> fields.setProperty("participants." + id, plan.encode()));
    }
}
