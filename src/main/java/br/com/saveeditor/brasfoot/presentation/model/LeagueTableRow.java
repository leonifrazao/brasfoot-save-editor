package br.com.saveeditor.brasfoot.presentation.model;

import br.com.saveeditor.brasfoot.domain.LeagueTableEntry;

public record LeagueTableRow(
        int position,
        int teamId,
        String teamName,
        int points,
        int played,
        int wins,
        int draws,
        int losses,
        int goalsFor,
        int goalsAgainst,
        int goalDifference
) {
    public static LeagueTableRow from(LeagueTableEntry entry) {
        return new LeagueTableRow(entry.position(), entry.teamId(), entry.teamName(), entry.points(), entry.played(),
                entry.wins(), entry.draws(), entry.losses(), entry.goalsFor(), entry.goalsAgainst(), entry.goalDifference());
    }
}
