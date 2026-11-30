package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.presentation.model.TeamRow;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SearchablePickerTest {
    @Test
    void searchesTeamNameAndAliasWithoutAccentsAndOnlySelectsOnConfirmation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TeamPicker picker = new TeamPicker("Pesquisar time");
            TeamRow saoPaulo = team(17, "São Paulo", "Tricolor");
            TeamRow reserve = team(32, "São Paulo B", "Paulista");
            List<TeamRow> changes = new ArrayList<>();
            picker.onSelection(changes::add);
            picker.setItems(List.of(reserve, saoPaulo));

            picker.setText("tricolor SAO");
            assertNull(picker.selection());
            assertTrue(changes.isEmpty());
            pressEnter(picker);
            assertSame(saoPaulo, picker.selection());
            assertEquals("São Paulo · 17", picker.getText());
            assertEquals(List.of(saoPaulo), changes);

            picker.setText("32");
            assertNull(picker.selection());
            assertNull(changes.get(1));
            pressEnter(picker);
            assertSame(reserve, picker.selection());
        });
    }

    @Test
    void refreshesSelectedLabelsByIdAndClearsSelectionsMissingFromTheNewList() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TeamPicker picker = new TeamPicker("Pesquisar time");
            picker.setItems(List.of(team(17, "São Paulo", "")));
            picker.selectByKey(17);
            TeamRow renamed = team(17, "São Paulo Futebol Clube", "SPFC");
            picker.setItems(List.of(renamed));
            assertSame(renamed, picker.selection());
            assertEquals("São Paulo Futebol Clube · 17", picker.getText());

            picker.setItems(List.of(team(23, "Bahia", "")));
            assertNull(picker.selection());
            assertTrue(picker.getText().isEmpty());
            picker.setText("sem resultado");
            pressEnter(picker);
            assertNull(picker.selection());
        });
    }

    private static TeamRow team(int id, String name, String alias) {
        return new TeamRow(id, name, alias, 0, null, null, null, null, null, null, List.of(), null, null, null);
    }

    private static void pressEnter(SearchablePicker<?> picker) {
        Object action = picker.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0));
        picker.getActionMap().get(action).actionPerformed(new ActionEvent(picker, ActionEvent.ACTION_PERFORMED, "enter"));
    }
}
