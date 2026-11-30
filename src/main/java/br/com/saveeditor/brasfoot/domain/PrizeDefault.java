package br.com.saveeditor.brasfoot.domain;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public record PrizeDefault(int minimum, int maximum) {
    public static Map<String, PrizeDefault> fromSchedule(Properties schedule) {
        var prizes = new HashMap<String, PrizeDefault>();
        for (String event : schedule.stringPropertyNames()) {
            String[] limits = schedule.getProperty(event).split(":", -1);
            if (limits.length != 2) throw new IllegalArgumentException("Valor padrão de premiação inválido.");
            prizes.put(event, new PrizeDefault(Integer.parseInt(limits[0]), Integer.parseInt(limits[1])));
        }
        return Map.copyOf(prizes);
    }
}
