package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.application.shared.SaveEdit;
import br.com.saveeditor.brasfoot.domain.CompetitionParticipants;
import br.com.saveeditor.brasfoot.util.CareerRuleProfile;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ParticipantEditsTest {
    private static final CompetitionParticipants LEAGUE = new CompetitionParticipants("league", "league.29", "Série B",
            2029, false, 2, List.of(new CompetitionParticipants.Division(2, "Série B", 20, List.of(20, 22))),
            List.of(new CompetitionParticipants.Club(31, "Clube Exemplo", 0, false, false)));

    @Test
    void planIsVisibleInSaveReviewWhenTheCareerPayloadHasNoChanges() {
        var edits = new ParticipantEdits();
        var plan = new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of(31, 2));
        var file = new SaveEdit.Preview(Path.of("carreira.s22"), List.of());

        edits.stage(LEAGUE, null, plan);

        assertEquals(plan, edits.current("league.29", null));
        String review = SaveReviewPanel.reviewText(edits.review(file));
        assertTrue(review.contains("Participantes de 2029 · Série B"));
        assertTrue(review.contains("Vagas · Série B  Padrão do jogo → 22"));
        assertTrue(review.contains("Clube Exemplo  Padrão do jogo → Série B"));
        assertTrue(file.steps().isEmpty());

        edits.markSaved(edits.changes());

        assertTrue(edits.isEmpty());
        assertEquals(file, edits.review(file));
    }

    @Test
    void preservesPendingEditsWhenOnlyAnEarlierVersionWasSaved() {
        var edits = new ParticipantEdits();
        var initial = new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of());
        var changed = new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of(31, 2));
        edits.stage(LEAGUE, null, initial);
        var saving = edits.changes();
        edits.stage(LEAGUE, null, changed);

        edits.markSaved(saving);

        assertEquals(Map.of("league.29", changed), edits.changes());
    }

    @Test
    void formatAloneAppearsInTheReview() {
        var edits = new ParticipantEdits();
        var format = new SeasonCompetitionFormat(2, SeasonCompetitionFormat.PER_GROUP, 2, 2, 0, true);
        var plan = new SeasonCompetitionPlan(2029, Map.of(), Map.of(), Map.of(2, format));

        edits.stage(LEAGUE, null, plan);

        var review = edits.review(new SaveEdit.Preview(Path.of("carreira.s22"), List.of()));
        assertTrue(SaveReviewPanel.reviewText(review).contains("2 grupos e mata-mata de 4 clubes"));
    }

    @Test
    void removingAPlanPreservesOtherRulesInTheProfile() {
        var edits = new ParticipantEdits();
        var original = new SeasonCompetitionPlan(2029, Map.of(2, 22), Map.of());
        var cleared = new SeasonCompetitionPlan(2029, Map.of(), Map.of());
        var profile = new Properties();
        profile.setProperty("blockAi", "true");
        profile.setProperty("prize.position.league.1", "1000");
        profile.setProperty("participants.league.29", original.encode());
        profile.setProperty("participants.cup.other", original.encode());
        edits.stage(LEAGUE, original, cleared);
        var request = new Properties();
        CareerRuleProfile.putParticipantChanges(request, edits.changes());

        var updated = CareerRuleProfile.withParticipantChanges(profile, request);

        assertNull(updated.getProperty("participants.league.29"));
        assertEquals(original.encode(), updated.getProperty("participants.cup.other"));
        assertEquals("1000", updated.getProperty("prize.position.league.1"));
        assertEquals("true", updated.getProperty("blockAi"));
    }
}
