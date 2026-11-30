package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.domain.CompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class CompetitionParticipantsPanel extends JPanel {
    private final CompetitionParticipants competition;
    private final Map<Integer, Integer> sizes = new TreeMap<>();
    private final Map<Integer, Integer> clubs = new TreeMap<>();
    private final Map<Integer, SeasonCompetitionFormat> formats = new TreeMap<>();
    private final JComboBox<CompetitionParticipants.Division> divisions;
    private final JComboBox<Integer> count = new JComboBox<>();
    private final SearchablePicker<CompetitionParticipants.Club> picker = new SearchablePicker<>(
            "Pesquisar clube…", CompetitionParticipants.Club::id, CompetitionParticipants.Club::name, club -> "");
    private final JComboBox<Destination> destination = new JComboBox<>();
    private final DefaultListModel<CompetitionParticipants.Club> current = new DefaultListModel<>();
    private final DefaultListModel<String> planned = new DefaultListModel<>();
    private final JButton assign = new JButton("Registrar ajuste");
    private final JButton undo = new JButton("Remover ajuste");
    private final JButton editFormat = new JButton("Editar fórmula…");
    private boolean refreshing;
    private boolean selectingDestination;
    private boolean proposedAssignment;

    CompetitionParticipantsPanel(CompetitionParticipants competition, SeasonCompetitionPlan existing) {
        super(new BorderLayout(0, 10));
        this.competition = competition;
        if (existing != null && existing.year() == competition.year()) {
            sizes.putAll(existing.sizes());
            clubs.putAll(existing.clubs());
            formats.putAll(existing.formats());
        }
        divisions = new JComboBox<>(competition.divisions().toArray(CompetitionParticipants.Division[]::new));
        divisions.setRenderer(SwingMainWindow.enumRenderer(CompetitionParticipants.Division::name));
        competition.divisions().stream().filter(division -> division.id() == competition.selectedDivision())
                .findFirst().ifPresent(divisions::setSelectedItem);

        JPanel form = new JPanel(new GridBagLayout());
        if (!competition.cup()) SwingMainWindow.addRow(form, "Divisão", divisions);
        SwingMainWindow.addRow(form, "Vagas na próxima temporada", count);
        if (!competition.cup()) SwingMainWindow.addRow(form, "Fórmula", editFormat);
        SwingMainWindow.addRow(form, "Clube", picker);
        SwingMainWindow.addRow(form, competition.cup() ? "Inscrição" : "Destino na próxima temporada", destination);
        var actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
        actions.add(assign);
        actions.add(undo);
        SwingMainWindow.addRow(form, "", actions);
        add(form, BorderLayout.NORTH);

        var lists = new JPanel(new GridLayout(1, 2, 10, 0));
        var currentClubs = new JList<>(current);
        currentClubs.setCellRenderer(SwingMainWindow.enumRenderer(CompetitionParticipants.Club::name));
        currentClubs.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting() || currentClubs.getSelectedValue() == null) return;
            picker.setSelection(currentClubs.getSelectedValue());
            proposedAssignment = false;
            updateDestination();
        });
        lists.add(list("Participantes atuais", currentClubs));
        lists.add(list("Ajustes para " + competition.year(), new JList<>(planned)));
        add(lists, BorderLayout.CENTER);
        JLabel hint = new JLabel(competition.cup()
                ? "As vagas restantes seguem a classificação do jogo no próximo sorteio."
                : "O jogo calcula o acesso e o rebaixamento, aplica os ajustes e completa as vagas restantes.");
        add(hint, BorderLayout.SOUTH);

        picker.setItems(competition.clubs());
        picker.onSelection(club -> {
            updateDestination();
            proposedAssignment = club != null && (competition.cup() ? !club.entered() : club.division() != division().id());
        });
        destination.addActionListener(event -> {
            if (!selectingDestination) proposedAssignment = true;
            updateButtons();
        });
        divisions.addActionListener(event -> {
            proposedAssignment = false;
            updateDivision();
        });
        count.setRenderer(SwingMainWindow.enumRenderer(value -> value == 0
                ? "Quantidade do jogo (" + division().currentSize() + ")" : value.toString()));
        count.addActionListener(event -> {
            if (refreshing || count.getSelectedItem() == null) return;
            int value = (Integer) count.getSelectedItem();
            int level = division().id();
            if (value == 0) sizes.remove(level);
            else sizes.put(level, value);
            updatePlanned();
        });
        assign.addActionListener(event -> {
            clubs.put(picker.selection().id(), ((Destination) destination.getSelectedItem()).id());
            proposedAssignment = false;
            updateButtons();
            updatePlanned();
        });
        undo.addActionListener(event -> {
            clubs.remove(picker.selection().id());
            proposedAssignment = false;
            updateDestination();
            updatePlanned();
        });
        editFormat.addActionListener(event -> editLeagueFormat());
        updateDivision();
    }

    SeasonCompetitionPlan plan() {
        var assignments = new TreeMap<>(clubs);
        if (proposedAssignment && assign.isEnabled()) {
            assignments.put(picker.selection().id(), ((Destination) destination.getSelectedItem()).id());
        }
        return new SeasonCompetitionPlan(competition.year(), sizes, assignments, formats);
    }

    private void editLeagueFormat() {
        var selected = division();
        int id = selected.id();
        int size = sizes.getOrDefault(id, selected.currentSize());
        var panel = new LeagueFormatPanel(selected, size, formats.get(id), competition.clubs().size());
        Object[] choices = {"Confirmar fórmula", "Manter fórmula da carreira", "Cancelar"};
        while (true) {
            int action = JOptionPane.showOptionDialog(this, panel, selected.name() + " · Fórmula de " + competition.year(),
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
            if (action == 0) {
                try {
                    formats.put(id, panel.read());
                    if (panel.clubCount() != selected.currentSize()) sizes.put(id, panel.clubCount());
                    else sizes.remove(id);
                    break;
                } catch (IllegalArgumentException invalid) {
                    JOptionPane.showMessageDialog(this, invalid.getMessage(), "Fórmula da liga", JOptionPane.ERROR_MESSAGE);
                }
            } else if (action == 1) {
                formats.remove(id);
                if (!selected.sizes().contains(size)) sizes.remove(id);
                break;
            } else {
                return;
            }
        }
        updateDivision();
    }

    private JComponent list(String title, JList<?> rows) {
        JScrollPane pane = new JScrollPane(rows);
        pane.setBorder(BorderFactory.createTitledBorder(title));
        pane.setPreferredSize(new Dimension(240, 176));
        return pane;
    }

    private CompetitionParticipants.Division division() { return (CompetitionParticipants.Division) divisions.getSelectedItem(); }

    private void updateDivision() {
        var selection = division();
        if (selection == null) return;
        refreshing = true;
        try {
            boolean hasFormula = formats.containsKey(selection.id());
            Integer[] choices = hasFormula ? new Integer[]{sizes.getOrDefault(selection.id(), 0)}
                    : java.util.stream.Stream.concat(java.util.stream.Stream.of(0), selection.sizes().stream()
                            .filter(size -> size != selection.currentSize())).toArray(Integer[]::new);
            count.setModel(new DefaultComboBoxModel<>(choices));
            count.setSelectedItem(sizes.getOrDefault(selection.id(), 0));
            count.setEnabled(!hasFormula && choices.length > 1);
            editFormat.setEnabled(selection.formatDates() >= 0);
            editFormat.setText(hasFormula ? "Editar fórmula planejada…" : "Editar fórmula…");
        } finally {
            refreshing = false;
        }
        current.clear();
        competition.clubs().stream()
                .filter(club -> club.entered() && (competition.cup() || club.division() == selection.id()))
                .sorted(Comparator.comparing(CompetitionParticipants.Club::name, String.CASE_INSENSITIVE_ORDER))
                .forEach(current::addElement);
        updateDestination();
        updatePlanned();
    }

    private void updateDestination() {
        var club = picker.selection();
        selectingDestination = true;
        try {
            selectDestination(club);
        } finally {
            selectingDestination = false;
        }
        destination.setEnabled(club != null);
        updateButtons();
    }

    private void selectDestination(CompetitionParticipants.Club club) {
        if (competition.cup()) {
            destination.setModel(new DefaultComboBoxModel<>(club != null && club.protectedClub()
                    ? new Destination[]{new Destination(1, "Incluir")}
                    : new Destination[]{new Destination(1, "Incluir"), new Destination(0, "Excluir")}));
        } else {
            List<Destination> entries = new java.util.ArrayList<>();
            if (club == null || !club.protectedClub()) entries.add(new Destination(0, "Sem divisão"));
            competition.divisions().forEach(division -> entries.add(new Destination(division.id(), division.name())));
            destination.setModel(new DefaultComboBoxModel<>(entries.toArray(Destination[]::new)));
        }
        int selected = club != null && clubs.containsKey(club.id()) ? clubs.get(club.id())
                : competition.cup() ? 1 : division().id();
        for (int index = 0; index < destination.getItemCount(); index++) {
            if (destination.getItemAt(index).id() == selected) destination.setSelectedIndex(index);
        }
    }

    private void updateButtons() {
        var club = picker.selection();
        var target = (Destination) destination.getSelectedItem();
        assign.setEnabled(club != null && target != null && !java.util.Objects.equals(clubs.get(club.id()), target.id()));
        undo.setEnabled(club != null && clubs.containsKey(club.id()));
    }

    private void updatePlanned() {
        planned.clear();
        for (var selection : competition.divisions()) {
            Integer size = sizes.get(selection.id());
            var format = formats.get(selection.id());
            if (size != null) planned.addElement(selection.name() + " · " + selection.currentSize() + " → " + size + " vagas"
                    + (competition.cup() || format != null ? "" : " · " + SeasonCompetitionParticipants.leagueRounds(size) + " rodadas"));
            if (format != null) planned.addElement(selection.name() + " · " + format.description());
        }
        competition.clubs().stream().filter(club -> clubs.containsKey(club.id()))
                .sorted(Comparator.comparing(CompetitionParticipants.Club::name, String.CASE_INSENSITIVE_ORDER))
                .forEach(club -> {
                    int target = clubs.get(club.id());
                    String origin = competition.cup() ? "" : destinationName(club.division()) + " → ";
                    planned.addElement(club.name() + " · " + origin + destinationName(target));
                });
    }

    private String destinationName(int target) {
        if (competition.cup()) return target == 1 ? "Incluir" : "Excluir";
        return competition.divisions().stream().filter(division -> division.id() == target)
                .map(CompetitionParticipants.Division::name).findFirst().orElse("Sem divisão");
    }

    private record Destination(int id, String label) {
        @Override public String toString() { return label; }
    }
}
