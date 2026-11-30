package br.com.saveeditor.brasfoot.application.ports.out;

import br.com.saveeditor.brasfoot.domain.League;
import br.com.saveeditor.brasfoot.domain.LeagueTableEntry;
import br.com.saveeditor.brasfoot.domain.Player;
import br.com.saveeditor.brasfoot.domain.Team;
import br.com.saveeditor.brasfoot.domain.CareerRules;
import br.com.saveeditor.brasfoot.domain.PrizeDefault;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;
import br.com.saveeditor.brasfoot.application.shared.LivePlayerChange;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface LiveGamePort {
    /** An empty club selects the sole human-controlled club in the active career. */
    Snapshot read(Path attachJdk, long pid, String club) throws IOException, InterruptedException;

    Career capture(Path attachJdk, long pid) throws IOException, InterruptedException;

    String applyPlayerChanges(Path attachJdk, long pid, String fingerprint, List<LivePlayerChange> changes)
            throws IOException, InterruptedException;

    int setOverallFrozen(Path attachJdk, long pid, Path original, LivePlayerChange.Target target, boolean frozen)
            throws IOException, InterruptedException;

    String apply(Path attachJdk, long pid, String fingerprint, byte[] edited) throws IOException, InterruptedException;

    CareerRules readCareerRules(Path attachJdk, long pid, Path original) throws IOException, InterruptedException;

    Map<String, PrizeDefault> readDefaultPrizes(Path attachJdk, long pid, Path original, String competitionId)
            throws IOException, InterruptedException;

    void writeCareerRules(Path attachJdk, long pid, Path original, CareerRules rules) throws IOException, InterruptedException;

    void writeParticipantPlans(Path attachJdk, long pid, Path original, Map<String, SeasonCompetitionPlan> changes)
            throws IOException, InterruptedException;

    record Career(Path library, String fingerprint, byte[] payload, Optional<Path> originalSave,
                  Optional<String> rulesWarning) {}

    /** Detached domain objects, with no association with a save or a writable session. */
    record Snapshot(Team club, List<Player> players, Optional<League> league, List<LeagueTableEntry> standings) {
        public Snapshot {
            players = List.copyOf(players);
            standings = List.copyOf(standings);
        }
    }
}
