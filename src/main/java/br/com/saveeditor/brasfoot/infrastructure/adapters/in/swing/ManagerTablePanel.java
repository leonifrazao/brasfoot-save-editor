package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.presentation.model.ManagerRow;
import br.com.saveeditor.brasfoot.presentation.model.TeamRow;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class ManagerTablePanel extends JPanel {
    private final Map<Integer, String> teamNames = new HashMap<>();
    private final RecordTable<ManagerRow> table = new RecordTable<>(ManagerRow::id, manager -> new Object[]{
            manager.id(), manager.name(), teamNames.getOrDefault(manager.teamId(), "Sem time"), manager.human(),
            manager.confidenceBoard(), manager.confidenceFans(), manager.trophies() == null ? 0 : manager.trophies().size()
    }, "ID", "Técnico", "Time", "Humano", "Diretoria", "Torcida", "Troféus");
    private final SearchField search = new SearchField("Nome do técnico ou do time", 18);
    private final JComboBox<String> type = new JComboBox<>(new String[]{"Todos", "Humanos", "Computador"});
    private final JLabel count = new JLabel();
    private List<ManagerRow> managers = List.of();

    ManagerTablePanel() {
        super(new BorderLayout(4, 4));
        JLabel searchLabel = new JLabel("Pesquisar");
        searchLabel.setLabelFor(search);
        JLabel typeLabel = new JLabel("Tipo");
        typeLabel.setLabelFor(type);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(searchLabel);
        controls.add(search);
        controls.add(typeLabel);
        controls.add(type);

        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.CENTER);
        top.add(count, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(table.scrollPane(), BorderLayout.CENTER);

        search.onSearch(this::filter);
        type.addActionListener(e -> filter());
        updateCount();
    }

    void setTeams(List<TeamRow> teams) {
        teamNames.clear();
        for (TeamRow team : teams) teamNames.put(team.id(), team.name());
        setManagers(managers);
    }

    void setManagers(List<ManagerRow> rows) {
        managers = rows;
        table.setRows(rows, rows.isEmpty());
        updateCount();
    }

    void onSelection(Consumer<ManagerRow> listener) {
        table.onSelection(listener);
    }

    ManagerRow selectedManager() {
        return table.selectedRecord();
    }

    private void filter() {
        var query = search.matcher();
        String selectedType = (String) type.getSelectedItem();
        table.filter(manager -> {
            boolean human = Boolean.TRUE.equals(manager.human());
            if (("Humanos".equals(selectedType) && !human) || ("Computador".equals(selectedType) && human)) return false;
            return query.test(manager.name()) || query.test(teamNames.get(manager.teamId()));
        });
        updateCount();
    }

    private void updateCount() {
        int found = table.getRowCount();
        count.setText(found == 1 ? "1 técnico encontrado" : found + " técnicos encontrados");
    }
}
