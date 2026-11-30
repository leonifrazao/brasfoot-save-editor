package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.presentation.model.TeamRow;

import java.util.Objects;

final class TeamPicker extends SearchablePicker<TeamRow> {
    TeamPicker(String placeholder) {
        super(placeholder, TeamRow::id, team -> team.name() + " · " + team.id(), TeamPicker::searchText);
    }

    static String searchText(TeamRow team) {
        return team.name() + " " + team.id() + " " + Objects.toString(team.alias(), "")
                + " " + SwingMainWindow.countryName(team.country()) + " "
                + Objects.toString(team.division(), "") + " " + Objects.toString(team.stadiumName(), "");
    }
}
