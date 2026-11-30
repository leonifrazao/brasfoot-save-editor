package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.domain.CompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat;

import javax.swing.*;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.text.ParseException;
import java.util.Arrays;

final class LeagueFormatPanel extends JPanel {
    private enum Mode {
        LEAGUE("Pontos corridos", false, false),
        LEAGUE_PLAYOFF("Pontos corridos e mata-mata", false, true),
        GROUPS("Grupos", true, false),
        GROUPS_PLAYOFF("Grupos e mata-mata", true, true);

        private final String label;
        private final boolean groups;
        private final boolean playoff;

        Mode(String label, boolean groups, boolean playoff) {
            this.label = label;
            this.groups = groups;
            this.playoff = playoff;
        }

        @Override public String toString() { return label; }
    }

    private static final String[] PHASES = {"Fase de 64", "Fase de 32", "Oitavas", "Quartas", "Semifinal", "Final"};
    private final CompetitionParticipants.Division division;
    private final JComboBox<Mode> mode = new JComboBox<>(Mode.values());
    private final JSpinner clubs;
    private final JSpinner groups;
    private final JComboBox<String> classification = new JComboBox<>(new String[]{
            "Melhores da classificação geral", "Melhores de cada grupo", "1º e 2º de cada grupo + melhores terceiros"});
    private final JSpinner qualifiers;
    private final JComboBox<Integer> turns = new JComboBox<>();
    private final JCheckBox[] returnLegs = new JCheckBox[PHASES.length];
    private final JCheckBox thirdPlace = new JCheckBox("Disputa de 3º lugar");
    private final JLabel preview = new JLabel(" ");
    private boolean refreshing;

    LeagueFormatPanel(CompetitionParticipants.Division division, int count, SeasonCompetitionFormat format, int limit) {
        super(new GridBagLayout());
        this.division = division;
        int initial = Math.max(4, Math.min(count, 128));
        clubs = new JSpinner(new SpinnerNumberModel(initial, 4, Math.max(initial, Math.min(limit, 128)), 1));
        groups = new JSpinner(new SpinnerNumberModel(format == null ? 2 : Math.max(2, format.groups()), 2, 32, 1));
        qualifiers = new JSpinner(new SpinnerNumberModel(format == null || format.qualifiers() == 0 ? 4 : format.qualifiers(),
                1, 128, 1));
        if (format != null) {
            boolean grouped = format.groups() > 1;
            mode.setSelectedItem(grouped ? (format.playoffSize() == 0 ? Mode.GROUPS : Mode.GROUPS_PLAYOFF)
                    : (format.playoffSize() == 0 ? Mode.LEAGUE : Mode.LEAGUE_PLAYOFF));
            classification.setSelectedIndex(Math.max(0, format.qualification() - 1));
            thirdPlace.setSelected(format.thirdPlace());
        }

        SwingMainWindow.addRow(this, "Formato", mode);
        SwingMainWindow.addRow(this, "Clubes", clubs);
        SwingMainWindow.addRow(this, "Grupos", groups);
        SwingMainWindow.addRow(this, "Turnos", turns);
        SwingMainWindow.addRow(this, "Classificação ao mata-mata", classification);
        SwingMainWindow.addRow(this, "Vagas conforme o critério", qualifiers);
        JPanel legs = new JPanel(new GridLayout(0, 3, 4, 0));
        for (int index = 0; index < returnLegs.length; index++) {
            returnLegs[index] = new JCheckBox(PHASES[index]);
            returnLegs[index].addActionListener(event -> refresh());
            legs.add(returnLegs[index]);
        }
        if (format != null) {
            int rounds = format.playoffRounds();
            for (int step = 0; step < rounds && step < returnLegs.length; step++) {
                returnLegs[returnLegs.length - rounds + step].setSelected((format.returnLegs() & (1 << step)) != 0);
            }
        }
        SwingMainWindow.addRow(this, "Ida e volta por fase", legs);
        SwingMainWindow.addRow(this, "", thirdPlace);
        SwingMainWindow.addRow(this, "", preview);
        mode.addActionListener(event -> refresh());
        clubs.addChangeListener(event -> refresh());
        groups.addChangeListener(event -> refresh());
        classification.addActionListener(event -> refresh());
        qualifiers.addChangeListener(event -> refresh());
        turns.addActionListener(event -> refresh());
        thirdPlace.addActionListener(event -> refresh());
        refresh();
        if (format != null && format.turns() != 0) turns.setSelectedItem(format.turns());
    }

    int clubCount() { return (Integer) clubs.getValue(); }

    SeasonCompetitionFormat read() {
        try {
            clubs.commitEdit();
            if (groups.isEnabled()) groups.commitEdit();
            if (qualifiers.isEnabled()) qualifiers.commitEdit();
        } catch (ParseException error) {
            throw new IllegalArgumentException("Informe números inteiros dentro dos limites exibidos.", error);
        }
        SeasonCompetitionFormat format = selectedFormat();
        format.validate(clubCount(), division.formatDates());
        return format;
    }

    private void refresh() {
        if (refreshing) return;
        refreshing = true;
        try {
            Mode selected = (Mode) mode.getSelectedItem();
            groups.setEnabled(selected.groups);
            classification.setEnabled(selected.groups && selected.playoff);
            qualifiers.setEnabled(selected.playoff && (!selected.groups || classification.getSelectedIndex() != 2));
            SeasonCompetitionFormat provisional = selectedFormat();
            Integer currentTurns = (Integer) turns.getSelectedItem();
            Integer[] options = Arrays.stream(provisional.supportedTurns(clubCount())).boxed().toArray(Integer[]::new);
            turns.setModel(new DefaultComboBoxModel<>(options));
            if (Arrays.asList(options).contains(currentTurns)) turns.setSelectedItem(currentTurns);
            else {
                var defaults = new SeasonCompetitionFormat(provisional.groups(), SeasonCompetitionFormat.NO_PLAYOFF,
                        0, 0, 0, false);
                turns.setSelectedItem(defaults.actualTurns(clubCount()));
            }
            turns.setEnabled(options.length > 1);
            int bracket = provisional.playoffSize();
            int phases = bracket <= 64 && Integer.bitCount(bracket) == 1 ? provisional.playoffRounds() : 0;
            for (int index = 0; index < returnLegs.length; index++) {
                returnLegs[index].setEnabled(selected.playoff && index >= returnLegs.length - phases);
            }
            thirdPlace.setEnabled(selected.playoff && bracket >= 4 && phases > 0);
            try {
                SeasonCompetitionFormat format = selectedFormat();
                format.validate(clubCount(), division.formatDates());
                preview.setText(format.tableDates(clubCount()) + " rodadas de classificação + "
                        + format.playoffDates() + " datas eliminatórias"
                        + " · " + division.formatDates() + " disponíveis");
            } catch (IllegalArgumentException error) {
                preview.setText("<html><body style='width:370px'>" + error.getMessage() + "</body></html>");
            }
        } finally {
            refreshing = false;
        }
    }

    private SeasonCompetitionFormat selectedFormat() {
        Mode selected = (Mode) mode.getSelectedItem();
        int groupCount = selected.groups ? (Integer) groups.getValue() : 1;
        int criterion = selected.playoff ? (selected.groups ? classification.getSelectedIndex() + 1
                : SeasonCompetitionFormat.OVERALL) : SeasonCompetitionFormat.NO_PLAYOFF;
        int places = !selected.playoff ? 0 : criterion == SeasonCompetitionFormat.BEST_THIRDS ? 2 : (Integer) qualifiers.getValue();
        var example = new SeasonCompetitionFormat(groupCount, criterion, places, 0, 0, false);
        int rounds = Math.min(returnLegs.length, example.playoffRounds());
        int mask = 0;
        for (int step = 0; step < rounds; step++) {
            if (returnLegs[returnLegs.length - rounds + step] != null && returnLegs[returnLegs.length - rounds + step].isSelected()) {
                mask |= 1 << step;
            }
        }
        Integer selectedTurns = (Integer) turns.getSelectedItem();
        return new SeasonCompetitionFormat(groupCount, criterion, places, selectedTurns == null ? 0 : selectedTurns,
                mask, rounds > 1 && thirdPlace.isSelected());
    }
}
