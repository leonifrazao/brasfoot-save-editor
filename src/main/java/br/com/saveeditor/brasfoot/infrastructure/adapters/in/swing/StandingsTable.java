package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.presentation.model.LeagueTableRow;

final class StandingsTable extends RecordTable<LeagueTableRow> {
    StandingsTable(boolean selectFirst) {
        super(selectFirst, LeagueTableRow::teamId, row -> new Object[]{
                row.position(), row.teamId(), row.teamName(), row.points(), row.played(), row.wins(), row.draws(),
                row.losses(), row.goalsFor(), row.goalsAgainst(), row.goalDifference()
        }, "Pos.", "ID", "Time", "Pts", "J", "V", "E", "D", "GP", "GC", "SG");
        for (int index = 0; index < getColumnCount(); index++) {
            getColumnModel().getColumn(index).setPreferredWidth(index == 2 ? 210 : 44);
        }
    }
}
