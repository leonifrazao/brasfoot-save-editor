package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.application.ports.in.record.PlayerTransferTerms;
import br.com.saveeditor.brasfoot.presentation.model.ManagerRow;
import br.com.saveeditor.brasfoot.presentation.model.PlayerRow;
import br.com.saveeditor.brasfoot.presentation.model.TeamRow;
import br.com.saveeditor.brasfoot.presentation.presenter.BrasfootPresenter;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

final class TransferPanel extends JTabbedPane {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private final BrasfootPresenter presenter;
    private final TeamPicker origin = new TeamPicker("Pesquisar time de origem");
    private final TeamPicker playerDestination = new TeamPicker("Pesquisar time de destino");
    private final SearchablePicker<ManagerRow> manager = new SearchablePicker<>(
            "Pesquisar técnico ou time atual", ManagerRow::id, this::managerLabel, row -> "");
    private final TeamPicker managerDestination = new TeamPicker("Pesquisar time de destino");
    private final RecordTable<PlayerRow> originRoster = rosterTable();
    private final RecordTable<PlayerRow> destinationRoster = rosterTable();
    private final SearchField playerSearch = new SearchField("Pesquisar jogador na origem", 22);
    private final JTextField transferFee = new JTextField(12);
    private final TransferDay transferDate;
    private final JTextField transferSalary = new JTextField(12);
    private final TransferDay transferContractEnd;
    private final JButton movePlayer = new JButton("Transferir jogador");
    private final JLabel transferSummary = new JLabel();
    private final JButton moveManager = new JButton("Transferir técnico");
    private final Map<Integer, String> teamNames = new HashMap<>();
    private List<ManagerRow> managers = List.of();

    TransferPanel(BrasfootPresenter presenter, JButton aiMarketRules) {
        this.presenter = presenter;
        transferDate = new TransferDay("Data no histórico", "Data do jogo", presenter::currentGameDate);
        transferContractEnd = new TransferDay("Fim do contrato", "Manter atual", this::contractEndOrGameDate);
        addTab("Jogadores", playerForm(aiMarketRules));
        addTab("Técnicos", managerForm());
        origin.onSelection(team -> loadRoster(origin, originRoster, true));
        playerDestination.onSelection(team -> loadRoster(playerDestination, destinationRoster, true));
        originRoster.onSelection(row -> updateButtons());
        manager.onSelection(row -> updateButtons());
        managerDestination.onSelection(team -> updateButtons());
        movePlayer.addActionListener(e -> transferSelectedPlayer());
        moveManager.addActionListener(e -> presenter.transferManager(manager.selection().id(), managerDestination.selection().id()));
        updateButtons();
    }

    void setTeams(List<TeamRow> rows) {
        teamNames.clear();
        rows.forEach(team -> teamNames.put(team.id(), team.name()));
        playerDestination.setItems(rows);
        managerDestination.setItems(rows);
        origin.setItems(rows);
        refreshRosters();
        updateManagerChoices();
    }

    void setManagers(List<ManagerRow> rows) {
        managers = rows;
        updateManagerChoices();
    }

    void clear() {
        setTeams(List.of());
        setManagers(List.of());
        playerSearch.setText("");
        clearTransferTerms();
    }

    private JPanel playerForm(JButton aiMarketRules) {
        JPanel selectors = new JPanel(new GridLayout(1, 2, 12, 0));
        selectors.add(rosterSelector("Time de origem", origin));
        selectors.add(rosterSelector("Time de destino", playerDestination));

        playerSearch.onSearch(() -> {
            var query = playerSearch.matcher();
            originRoster.filter(row -> query.test(row.name() + " " + row.id()));
        });
        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.add(selectors, BorderLayout.CENTER);
        JPanel search = new JPanel(new BorderLayout(8, 0));
        search.add(playerSearch, BorderLayout.WEST);
        search.add(aiMarketRules, BorderLayout.EAST);
        header.add(search, BorderLayout.SOUTH);

        JPanel rosters = new JPanel(new GridLayout(1, 2, 12, 0));
        rosters.add(originRoster.scrollPane());
        rosters.add(destinationRoster.scrollPane());

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        actions.add(transferSummary);
        actions.add(movePlayer);
        JPanel footer = new JPanel(new BorderLayout(0, 8));
        footer.add(transferTermsForm(), BorderLayout.CENTER);
        footer.add(actions, BorderLayout.SOUTH);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        panel.add(header, BorderLayout.NORTH);
        panel.add(rosters, BorderLayout.CENTER);
        panel.add(footer, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel transferTermsForm() {
        JPanel form = new JPanel(new GridLayout(1, 4, 10, 0));
        form.setBorder(BorderFactory.createTitledBorder("Detalhes opcionais"));
        form.add(transferField("Valor da transferência", transferFee, "0 (gratuita)"));
        form.add(transferDate);
        form.add(transferField("Novo salário", transferSalary, "Manter atual"));
        form.add(transferContractEnd);
        transferDate.setToolTipText("DD/MM/AAAA. O jogador muda de time imediatamente.");
        return form;
    }

    private JPanel transferField(String label, JTextField field, String placeholder) {
        var group = new JPanel(new BorderLayout(0, 4));
        var caption = new JLabel(label);
        caption.setLabelFor(field);
        field.putClientProperty("JTextField.placeholderText", placeholder);
        group.add(caption, BorderLayout.NORTH);
        group.add(field, BorderLayout.CENTER);
        return group;
    }

    private void transferSelectedPlayer() {
        PlayerRow selected = selectedPlayer();
        PlayerTransferTerms terms;
        try {
            Integer fee = readAmount(transferFee, "Valor da transferência");
            terms = new PlayerTransferTerms(fee == null ? 0 : fee, transferDate.selectedDate(),
                    readAmount(transferSalary, "Novo salário"), transferContractEnd.selectedDate());
        } catch (IllegalArgumentException e) {
            JOptionPane.showMessageDialog(this, e.getMessage(), "Dados da transferência", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (presenter.transferPlayer(origin.selection().id(), selected.id(), playerDestination.selection().id(), terms)) {
            clearTransferTerms();
            if (selected.draftKey() < 0) destinationRoster.revealRecord(selected.draftKey());
        }
    }

    private Integer readAmount(JTextField field, String label) {
        String text = field.getText().strip();
        if (text.isEmpty()) return null;
        try {
            if (text.matches("[0-9]{1,3}(\\.[0-9]{3})+")) text = text.replace(".", "");
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            field.requestFocusInWindow();
            throw new IllegalArgumentException(label + " deve ser um número inteiro de até " + Integer.MAX_VALUE + ".");
        }
    }

    private void clearTransferTerms() {
        transferFee.setText("");
        transferSalary.setText("");
        transferDate.clear();
        transferContractEnd.clear();
    }

    private LocalDate contractEndOrGameDate() {
        Long timestamp = selectedPlayer().contractEnd();
        if (timestamp == null || timestamp <= 0) return presenter.currentGameDate();
        long millis = timestamp < 100_000_000_000L ? timestamp * 1000 : timestamp;
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private JPanel rosterSelector(String label, TeamPicker club) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        JLabel title = new JLabel(label);
        title.setLabelFor(club);
        panel.add(title, BorderLayout.NORTH);
        panel.add(club, BorderLayout.CENTER);
        return panel;
    }

    private static RecordTable<PlayerRow> rosterTable() {
        var table = new RecordTable<PlayerRow>(false, PlayerRow::draftKey, row -> new Object[]{row.id(), row.name()},
                "ID", "Jogador");
        var id = table.getColumnModel().getColumn(0);
        id.setPreferredWidth(60);
        id.setMaxWidth(90);
        return table;
    }

    private JPanel managerForm() {
        JPanel form = new JPanel(new GridBagLayout());
        SwingMainWindow.addRow(form, "Técnico", manager);
        SwingMainWindow.addRow(form, "Time de destino", managerDestination);
        SwingMainWindow.addRow(form, "", moveManager);
        return wrap(form, new JLabel("Se o destino tiver um técnico de computador, ele assume o clube de origem ou fica sem clube."));
    }

    private JPanel wrap(JPanel form, JLabel hint) {
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(form, BorderLayout.CENTER);
        content.add(hint, BorderLayout.SOUTH);
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        panel.add(content);
        return panel;
    }

    void refreshRosters() {
        loadRoster(origin, originRoster, false);
        loadRoster(playerDestination, destinationRoster, false);
    }

    private void loadRoster(TeamPicker club, RecordTable<PlayerRow> table, boolean newClub) {
        TeamRow team = club.selection();
        table.setRows(team == null ? List.of() : presenter.rosterForTransfer(team.id()), newClub);
        updateButtons();
    }

    private PlayerRow selectedPlayer() {
        return originRoster.selectedRecord();
    }

    private String managerLabel(ManagerRow row) {
        String club = teamNames.getOrDefault(row.teamId(), "Sem clube");
        return row.name() + " · " + club + " · " + row.id();
    }

    private void updateManagerChoices() {
        manager.setItems(managers);
        updateButtons();
    }

    private void updateButtons() {
        TeamRow from = origin.selection();
        TeamRow to = playerDestination.selection();
        PlayerRow player = selectedPlayer();
        movePlayer.setEnabled(from != null && player != null && to != null && from.id() != to.id());
        transferDate.setAvailable(!teamNames.isEmpty());
        transferContractEnd.setAvailable(player != null);
        transferSummary.setText(player == null && to == null ? "Selecione um jogador e o time de destino."
                : "Jogador: " + (player == null ? "—" : player.name())
                + "   ·   Destino: " + (to == null ? "—" : to.name()));

        ManagerRow coach = manager.selection();
        TeamRow club = managerDestination.selection();
        moveManager.setEnabled(coach != null && club != null && !Objects.equals(coach.teamId(), club.id()));
    }

    private static final class TransferDay extends JPanel {
        private final JCheckBox useCustomDate;
        private final JSpinner picker = SwingMainWindow.dayPicker();
        private final JFormattedTextField input = ((JSpinner.DateEditor) picker.getEditor()).getTextField();

        TransferDay(String label, String placeholder, Supplier<LocalDate> initialDate) {
            super(new BorderLayout(0, 4));
            useCustomDate = new JCheckBox(label);
            input.getAccessibleContext().setAccessibleName(label);
            input.putClientProperty("JTextField.placeholderText", placeholder);
            add(useCustomDate, BorderLayout.NORTH);
            add(picker, BorderLayout.CENTER);
            useCustomDate.addActionListener(e -> {
                if (useCustomDate.isSelected()) {
                    try {
                        LocalDate date = initialDate.get();
                        picker.setValue(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()));
                        input.setValue(picker.getValue());
                        picker.setEnabled(true);
                    } catch (RuntimeException ex) {
                        clear();
                        JOptionPane.showMessageDialog(this, ex.getMessage(), label, JOptionPane.ERROR_MESSAGE);
                    }
                } else {
                    clear();
                }
            });
            clear();
        }

        void setAvailable(boolean available) {
            useCustomDate.setEnabled(available);
            picker.setEnabled(available && useCustomDate.isSelected());
        }

        LocalDate selectedDate() {
            if (!useCustomDate.isSelected()) return null;
            try {
                return LocalDate.parse(input.getText().strip(), DATE_FORMAT);
            } catch (DateTimeParseException e) {
                input.requestFocusInWindow();
                throw new IllegalArgumentException(useCustomDate.getText() + " deve ser uma data no formato DD/MM/AAAA.");
            }
        }

        void clear() {
            useCustomDate.setSelected(false);
            picker.setEnabled(false);
            input.setText("");
        }
    }

}
