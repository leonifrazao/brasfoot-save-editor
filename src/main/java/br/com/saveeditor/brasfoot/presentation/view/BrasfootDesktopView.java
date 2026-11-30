package br.com.saveeditor.brasfoot.presentation.view;

import br.com.saveeditor.brasfoot.application.shared.SaveEdit;
import br.com.saveeditor.brasfoot.domain.LeagueRules;
import br.com.saveeditor.brasfoot.domain.CareerRuleCompetition;
import br.com.saveeditor.brasfoot.presentation.model.LeagueRow;
import br.com.saveeditor.brasfoot.presentation.model.LeagueTableRow;
import br.com.saveeditor.brasfoot.presentation.model.CountryRow;
import br.com.saveeditor.brasfoot.presentation.model.CalendarRoundRow;
import br.com.saveeditor.brasfoot.presentation.model.ManagerRow;
import br.com.saveeditor.brasfoot.presentation.model.PlayerRow;
import br.com.saveeditor.brasfoot.presentation.model.TeamRow;

import java.nio.file.Path;
import java.util.List;

public interface BrasfootDesktopView {
    void showSessionOpened(String sessionId, Path savePath);

    void showSessionClosed();

    void showEditHistory(SaveEdit.HistoryStatus history);

    void showSaveWritten(Path outputPath);

    boolean confirmGameBackup(Path savePath, Path backupPath);

    void showTeams(List<TeamRow> teams);

    void showPlayers(int teamId, List<PlayerRow> players);

    void showManagers(List<ManagerRow> managers);

    void showLeagues(List<LeagueRow> leagues);

    void showRuleCompetitions(List<CareerRuleCompetition> competitions);

    void showLeagueTable(String leagueId, List<LeagueTableRow> table);

    void showLeagueRules(String leagueId, LeagueRules rules);

    void showCountries(List<CountryRow> countries);

    void showCalendar(List<CalendarRoundRow> rounds);

    void showStatus(String message);

    void showError(String title, String message);
}
