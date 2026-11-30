package br.com.saveeditor.brasfoot.domain;

public record LeagueRules(String name, String divisionName, String upperDivision, String lowerDivision,
                          int promoted, int promotionPlayoffSpots, int relegated, int directlyRelegated,
                          boolean promotionEditable, boolean promotionPlayoffEditable, boolean relegationEditable) {
    public record Update(String name, String divisionName, Integer promoted, Integer promotionPlayoffSpots,
                         Integer relegated, Integer directlyRelegated) {}
}
