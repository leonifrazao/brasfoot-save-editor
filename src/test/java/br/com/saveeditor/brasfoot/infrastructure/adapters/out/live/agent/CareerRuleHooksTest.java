package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import br.com.saveeditor.brasfoot.util.CompetitionIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

public class CareerRuleHooksTest {
    @AfterEach void clearCareer() {
        Holder.SR = null;
    }

    @Test void blocksDealsBetweenAiClubsAndPreservesHumanDealsFreeAgentsAndLoanReturns() throws Exception {
        Club first = new Club(false);
        Club second = new Club(false);
        Club human = new Club(true);
        Club freeAgents = new Club(false);
        Holder.SR = new Career("one", List.of(first, second, human));
        var settings = new Properties();
        settings.setProperty("blockAi", "true");
        CareerRuleHooks.configure(Holder.class, "one", settings);

        assertTrue(CareerRuleHooks.blockTransfer(new Player(first), second, false));
        assertFalse(CareerRuleHooks.blockTransfer(new Player(first), human, false));
        assertFalse(CareerRuleHooks.blockTransfer(new Player(freeAgents), first, false));
        assertFalse(CareerRuleHooks.blockTransfer(new Player(first), second, true));
        Holder.SR = new Career("other", List.of(first, second));
        assertFalse(CareerRuleHooks.blockClubs(first, second));
    }

    @Test void usesExactPrizesAndSingleFinalOnlyForTheSelectedCompetition() throws Exception {
        var league = new Competition(1, new Country(29), 1);
        var cup = new Competition(2, new Country(29), 0);
        var otherCup = new Competition(2, new Country(31), 0);
        var settings = new Properties();
        settings.setProperty("prize.position." + CompetitionIdentity.of(league) + ".1", "1000");
        settings.setProperty("prize.round." + CompetitionIdentity.of(cup) + ".4", "0");
        settings.setProperty("singleFinal." + CompetitionIdentity.of(cup), "true");
        Holder.SR = new Career("one", List.of());
        CareerRuleHooks.configure(Holder.class, "one", settings);

        assertEquals(1000, CareerRuleHooks.leaguePrize(50, league, 0));
        assertEquals(50, CareerRuleHooks.leaguePrize(50, league, 1));
        assertEquals(0, CareerRuleHooks.roundPrize(50, new Round(new Stage(cup), 4)));
        assertEquals(50, CareerRuleHooks.roundPrize(50, new Round(new Stage(cup), 2)));
        assertFalse(CareerRuleHooks.finalLegs(true, new Stage(cup), List.of("A", "B")));
        assertTrue(CareerRuleHooks.finalLegs(true, new Stage(otherCup), List.of("A", "B")));
        assertTrue(CareerRuleHooks.finalLegs(true, new Stage(cup), List.of("A", "B", "C", "D")));
    }

    private static final class Holder { static Career SR; }
    private record Career(String bj, List<Club> aj) {}
    public record Club(boolean human) { public Boolean jZ() { return human; } }
    public record Player(Club club) { public Club fg() { return club; } }
    public record Country(int id) { public int jc() { return id; } }
    public record Competition(int kind, Country country, int division) {
        public int b() { return kind; }
        public Country yg() { return country; }
        public int ip() { return division; }
    }
    public record Stage(Competition competition) { public Competition yT() { return competition; } }
    public record Round(Stage stage, int clubs) {
        public Stage zT() { return stage; }
        public int zU() { return clubs; }
    }
}
