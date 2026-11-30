package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.domain.CareerRuleCompetition;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.GridBagLayout;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class CupEditorPanel extends JPanel {
    private final SearchablePicker<CareerRuleCompetition> picker;
    private final JTextField name = new JTextField(24);
    private final JButton rename = new JButton("Aplicar nome");
    private final JButton prizes;
    private final JButton participants = new JButton("Participantes…");
    private boolean prizesAvailable;
    private boolean participantsAvailable;

    CupEditorPanel(String label, String prompt, String prizeLabel, BiConsumer<String, String> renameCompetition,
                   Consumer<CareerRuleCompetition> openPrizes, Consumer<CareerRuleCompetition> openParticipants) {
        super(new BorderLayout());
        picker = new SearchablePicker<>(prompt, CareerRuleCompetition::id, CareerRuleCompetition::name, competition -> "");
        prizes = new JButton(prizeLabel);
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        SwingMainWindow.addRow(form, label, picker);
        SwingMainWindow.addRow(form, "Nome da competição", name);
        JPanel actions = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEADING, 6, 0));
        actions.add(rename);
        actions.add(prizes);
        if (openParticipants != null) {
            actions.add(participants);
            participants.addActionListener(event -> openParticipants.accept(picker.selection()));
        }
        SwingMainWindow.addRow(form, "", actions);
        add(form, BorderLayout.NORTH);
        picker.onSelection(cup -> showSelection());
        name.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { updateButtons(); }
            @Override public void removeUpdate(DocumentEvent event) { updateButtons(); }
            @Override public void changedUpdate(DocumentEvent event) { updateButtons(); }
        });
        rename.addActionListener(event -> renameCompetition.accept(picker.selection().id(), name.getText()));
        prizes.addActionListener(event -> openPrizes.accept(picker.selection()));
        showSelection();
    }

    void setCompetitions(List<CareerRuleCompetition> competitions) {
        picker.setItems(competitions);
        showSelection();
    }

    void setPrizesAvailable(boolean enabled) {
        prizesAvailable = enabled;
        updateButtons();
    }

    void setParticipantsAvailable(boolean enabled) {
        participantsAvailable = enabled;
        updateButtons();
    }

    private void showSelection() {
        CareerRuleCompetition competition = picker.selection();
        name.setEnabled(competition != null);
        name.setText(competition == null ? "" : competition.savedName());
        updateButtons();
    }

    private void updateButtons() {
        CareerRuleCompetition competition = picker.selection();
        String newName = name.getText().strip();
        rename.setEnabled(competition != null && !newName.isEmpty() && !newName.equals(competition.savedName()));
        prizes.setEnabled(competition != null && prizesAvailable);
        participants.setEnabled(competition != null && competition.nationalCup() && participantsAvailable);
    }
}
