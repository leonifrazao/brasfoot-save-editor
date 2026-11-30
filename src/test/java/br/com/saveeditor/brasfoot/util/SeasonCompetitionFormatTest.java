package br.com.saveeditor.brasfoot.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SeasonCompetitionFormatTest {
    @Test
    void fiftyTeamsFitAnEighteenRoundGroupStageAndMixedLegPlayoff() {
        var format = new SeasonCompetitionFormat(5, SeasonCompetitionFormat.OVERALL, 16, 2, 7, true);

        format.validate(50, 25);

        assertEquals(18, format.tableDates(50));
        assertEquals(7, format.playoffDates());
        assertTrue(format.legs()[2]);
        assertFalse(format.legs()[3]);
        assertThrows(IllegalArgumentException.class, () -> format.validate(50, 24));
        assertThrows(IllegalArgumentException.class, () -> format.validate(51, 35));
    }

    @Test
    void enforcesNativeBracketAndTurnCombinations() {
        var perGroup = new SeasonCompetitionFormat(5, SeasonCompetitionFormat.PER_GROUP, 2, 2, 0, false);
        var third = new SeasonCompetitionFormat(6, SeasonCompetitionFormat.BEST_THIRDS, 2, 2, 0, false);
        var single = new SeasonCompetitionFormat(1, SeasonCompetitionFormat.NO_PLAYOFF, 0, 1, 0, false);

        assertThrows(IllegalArgumentException.class, () -> perGroup.validate(50, 54));
        third.validate(48, 54);
        assertEquals(16, third.playoffSize());
        single.validate(26, 25);
        assertEquals(25, single.tableDates(26));
        assertThrows(IllegalArgumentException.class, () -> single.validate(20, 54));
    }

    @Test
    void savesAFormatWithoutDeletingPlansMadeByPreviousVersions() {
        var old = SeasonCompetitionPlan.parse("2029|2:22|31:2");
        var format = new SeasonCompetitionFormat(5, SeasonCompetitionFormat.OVERALL, 16, 2, 7, true);
        var next = new SeasonCompetitionPlan(2029, Map.of(), Map.of(), Map.of(2, format));

        assertEquals(Map.of(2, 22), old.sizes());
        assertEquals(Map.of(31, 2), old.clubs());
        assertEquals(Map.of(), old.formats());
        assertFalse(next.empty());
        assertEquals(next, SeasonCompetitionPlan.parse(next.encode()));
    }
}
