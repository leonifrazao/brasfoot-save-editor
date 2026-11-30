package br.com.saveeditor.brasfoot.util;

import br.com.saveeditor.brasfoot.domain.CareerRules;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

public class SeasonCompetitionParticipantsTest {
    @Test
    void preparesNextRosterWithoutEditingCurrentTables() {
        var country = new Country();
        var root = new Game(46);
        var plan = new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of(1, 2, 50, 2));

        var next = SeasonCompetitionParticipants.prepareLeagues(root, country, plan, true);

        assertEquals(20, next.get(1).size());
        assertEquals(22, next.get(2).size());
        assertTrue(next.get(2).stream().anyMatch(team -> SeasonCompetitionParticipants.id(team) == 1));
        assertTrue(next.get(2).stream().anyMatch(team -> SeasonCompetitionParticipants.id(team) == 50));
        assertEquals(20, country.eb().get(1).yi().yK().size());
        assertEquals(50, country.ek().get(0).lk());
    }

    @Test
    void protectsTheManagedClubAndRejectsSizesWithoutEnoughDates() {
        var country = new Country();
        var root = new Game(38);

        assertThrows(IllegalArgumentException.class, () -> SeasonCompetitionParticipants.prepareLeagues(root, country,
                new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of()), true));
        assertThrows(IllegalArgumentException.class, () -> SeasonCompetitionParticipants.prepareLeagues(root, country,
                new SeasonCompetitionPlan(2029, Map.of(), Map.of(1, 0)), true));

        assertEquals(20, country.eb().get(0).yi().yK().size());
        assertEquals(20, country.eb().get(1).yi().yK().size());
    }

    @Test
    void keepsParticipantPlansAlongsideOtherCareerRules() {
        var plan = new SeasonCompetitionPlan(2029, Map.of(2, 18), Map.of(25, 2, 18, 0));
        var before = new CareerRules(true, Set.of("cup"), Map.of("round.cup.2", 0)).withParticipants("league.1", plan);
        var file = new Properties();

        before.writeTo(file);

        assertEquals(before, CareerRules.fromProfile(CareerRuleProfile.validated(file)));
    }

    public record Team(int lk, boolean human) {
        public Boolean jZ() { return human; }
    }

    public record Stage(int getDivisao, List<Team> yK) {
        public int ze() { return -1; }
    }

    public record Division(int ip, Stage yi) {
        public int getnRebaixados() { return 4; }
    }

    public record Day(int b) {
        public boolean e() { return true; }
    }

    public record Game(int dates) {
        public List<Day> R() { return IntStream.range(0, dates).mapToObj(i -> new Day(1)).toList(); }
    }

    public static final class Country {
        private final List<Division> divisions = List.of(
                new Division(1, new Stage(1, clubs(1, 21))),
                new Division(2, new Stage(2, clubs(21, 41))));
        private final List<Team> outside = clubs(50, 56);

        public int jc() { return 1; }
        public List<Division> eb() { return divisions; }
        public List<Team> ek() { return outside; }

        private static List<Team> clubs(int first, int afterLast) {
            return new ArrayList<>(IntStream.range(first, afterLast).mapToObj(id -> new Team(id, id == 1)).toList());
        }
    }
}
