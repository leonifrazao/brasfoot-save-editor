package br.com.saveeditor.brasfoot.domain;

public record CareerRuleCompetition(String id, String name, String savedName, int kind, int positions) {
    public boolean tablePrize() { return kind == 1 || kind == 3; }

    public boolean nationalCup() { return kind == 2; }

    public boolean cup() { return !tablePrize(); }
}
