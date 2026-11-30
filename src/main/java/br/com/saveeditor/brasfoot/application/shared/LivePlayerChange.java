package br.com.saveeditor.brasfoot.application.shared;

public record LivePlayerChange(Target target, Attribute attribute, int before, int after) {
    public record Target(int teamId, int playerIndex, String name) {}

    public enum Attribute {
        OVERALL, ENERGY, GOALKEEPING, SPEED, TECHNIQUE, PASSING, TACKLING, PLAYMAKING, FINISHING
    }

    public LivePlayerChange reversed() {
        return new LivePlayerChange(target, attribute, after, before);
    }
}
