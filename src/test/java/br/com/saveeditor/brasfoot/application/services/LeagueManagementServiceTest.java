package br.com.saveeditor.brasfoot.application.services;

import br.com.saveeditor.brasfoot.application.ports.out.SessionStatePort;
import br.com.saveeditor.brasfoot.domain.LeagueRules;
import br.com.saveeditor.brasfoot.domain.NavegacaoState;
import br.com.saveeditor.brasfoot.domain.SaveContext;
import br.com.saveeditor.brasfoot.domain.Session;
import f.s;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LeagueManagementServiceTest {
    private static final String SECOND_DIVISION = "root.ao[0].ds[1].YL";
    private final UUID id = UUID.randomUUID();
    private final Division first = new Division(1);
    private final Division second = new Division(2);
    private final Division third = new Division(3);
    private final SessionStatePort state = mock(SessionStatePort.class);
    private final SessionResolver resolver = mock(SessionResolver.class);
    private final LeagueManagementService service = new LeagueManagementService(state, resolver, null);

    LeagueManagementServiceTest() {
        var root = new Root(List.of(new Country(List.of(first, second, third))));
        var context = new SaveContext(new NavegacaoState(root, null, "liga.s22"), null);
        when(resolver.loadRequired(id)).thenReturn(new Session(id, context));
    }

    @Test
    void sharesTheExchangeBetweenDivisionsAndRenamesBothPhases() {
        first.rebaixadosDireto = 3;
        var result = service.updateRules(id, SECOND_DIVISION,
                new LeagueRules.Update(" Liga de teste ", " Segunda divisão ", 3, 1, 2, null));

        assertEquals("Liga de teste", result.name());
        assertEquals("Segunda divisão", second.ZU.nomeDivisao);
        assertEquals("Liga de teste", second.ZU.nomeLiga);
        assertEquals(3, first.nRebaixados);
        assertEquals(2, first.rebaixadosDireto);
        assertEquals(1, result.promotionPlayoffSpots());
        assertEquals(2, result.directlyRelegated());
        assertEquals(2, service.getRules(id, "root.ao[0].ds[2].YL").promoted());
    }

    @Test
    void rejectsSlotsThatWouldOverlapInTheAdjacentDivisionBeforeWritingNames() {
        third.nRebaixados = 6;
        assertThrows(IllegalArgumentException.class, () -> service.updateRules(id, SECOND_DIVISION,
                new LeagueRules.Update("Novo nome", null, null, null, 5, null)));
        assertEquals("Liga", second.YL.nomeLiga);
        assertEquals(4, second.nRebaixados);
        verifyNoInteractions(state);
    }

    @Test
    void keepsTheNameEditableAfterAPlayoffIsDefined() {
        second.agA = new Object();
        second.vagasSobemPeloMataMata = 2;
        assertTrue(service.getRules(id, SECOND_DIVISION).promotionEditable());
        assertFalse(service.getRules(id, SECOND_DIVISION).promotionPlayoffEditable());
        assertThrows(IllegalArgumentException.class, () -> service.updateRules(id, SECOND_DIVISION,
                new LeagueRules.Update(null, null, 5, null, null, null)));
        assertEquals(4, first.nRebaixados);

        var renamed = service.updateRules(id, SECOND_DIVISION,
                new LeagueRules.Update("Liga renomeada", null, null, null, null, null));
        assertEquals("Liga renomeada", renamed.name());
    }

    @Test
    void namesTheSecondPhaseAndUpdatesDirectSlotsBeforeTheTurnOfTheSeason() {
        first.GU = true;
        second.GU = true;
        third.GU = true;
        third.agA = new Object();
        third.vagasSobemPeloMataMata = 2;
        second.YL.var0 = 1020;
        second.ZU.nomeLiga = null;
        second.ZU.nomeDivisao = null;
        second.ZU.Za.addAll(List.of(new Object(), new Object()));
        second.ZU.Zb.subList(8, 10).clear();
        String secondPhase = "root.ao[0].ds[1].ZU";

        var phase = service.getLeagues(id).stream().filter(league -> league.id().equals(secondPhase)).findFirst().orElseThrow();
        assertEquals("Liga - Divisão 2 · 2ª fase", phase.name());
        assertEquals(8, phase.teamCount());
        var before = service.getRules(id, secondPhase);
        assertEquals("Liga", before.name());
        assertEquals("Divisão 2", before.divisionName());
        assertTrue(before.promotionEditable());
        assertTrue(before.relegationEditable());
        assertFalse(before.promotionPlayoffEditable());

        var invalid = assertThrows(IllegalArgumentException.class, () -> service.updateRules(id, secondPhase,
                new LeagueRules.Update(null, null, 3, null, null, null)));
        assertTrue(invalid.getMessage().contains("promove os finalistas"));
        assertThrows(IllegalArgumentException.class, () -> service.updateRules(id, "root.ao[0].ds[0].YL",
                new LeagueRules.Update(null, null, null, null, 3, null)));

        var changed = service.updateRules(id, secondPhase,
                new LeagueRules.Update(null, null, 2, null, 3, null));
        assertEquals(changed, service.getRules(id, SECOND_DIVISION));
        assertEquals(2, first.nRebaixados);
        assertEquals(3, second.nRebaixados);
        assertEquals(3, second.rebaixadosDireto);
        assertEquals(2, third.vagasSobemPeloMataMata);
        assertThrows(IllegalArgumentException.class, () -> service.updateRules(id, secondPhase,
                new LeagueRules.Update(null, null, null, null, 4, null)));

        service.updateRules(id, secondPhase, new LeagueRules.Update(null, "Segunda", null, null, null, null));
        assertEquals("Liga - Segunda · 2ª fase", service.getLeagues(id).stream()
                .filter(league -> league.id().equals(secondPhase)).findFirst().orElseThrow().name());
    }

    private record Root(List<Country> ao) {
        private static final List<Country> ap = List.of();
    }

    private record Country(List<Division> ds) {}

    private record Team(int mU) {}

    private static final class Division {
        final int divisao;
        final s YL = new s();
        final s ZU = new s();
        int nRebaixados = 4;
        int rebaixadosDireto = 4;
        int vagasSobemPeloMataMata;
        Object agA;
        Object agB;
        boolean GU;

        Division(int number) {
            divisao = number;
            for (s stage : List.of(YL, ZU)) {
                stage.nomeLiga = "Liga";
                stage.nomeDivisao = "Divisão " + number;
                for (int i = 0; i < 10; i++) stage.Zb.add(new Team(number * 10 + i));
            }
        }
    }
}
