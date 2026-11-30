package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.application.ports.out.LiveGamePort;
import br.com.saveeditor.brasfoot.application.shared.LivePlayerChange;
import br.com.saveeditor.brasfoot.application.shared.SaveEdit;
import br.com.saveeditor.brasfoot.domain.CareerRuleCompetition;
import br.com.saveeditor.brasfoot.domain.CareerRules;
import br.com.saveeditor.brasfoot.domain.LeagueRules;
import br.com.saveeditor.brasfoot.domain.Player;
import br.com.saveeditor.brasfoot.presentation.model.*;
import br.com.saveeditor.brasfoot.presentation.presenter.BrasfootPresenter;
import br.com.saveeditor.brasfoot.presentation.view.BrasfootDesktopView;
import br.com.saveeditor.brasfoot.util.CareerRuleProfile;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;
import br.com.saveeditor.brasfoot.domain.enums.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.List;
import java.util.function.Function;
import java.util.concurrent.ExecutionException;
import javax.swing.BoxLayout;

/** Swing desktop interface: native Java widgets, with no platform-specific UI libraries. */
public final class SwingMainWindow extends JFrame implements BrasfootDesktopView {
    private final BrasfootPresenter presenter;
    private final JTabbedPane tabs = new JTabbedPane();
    private final TransferPanel transfers;
    private final LiveGamePort liveGame;
    private final LiveEditorPanel liveEditor;
    private final boolean liveMode;
    private LiveEditorPanel.Connection liveConnection;
    private String liveFingerprint;
    private Path liveOriginalSave;
    private Path openedSave;
    private boolean freezeInProgress;
    private boolean rulesBusy;
    private final ParticipantEdits participantEdits = new ParticipantEdits();
    private final JButton aiMarketRules = new JButton("Mercado da IA…");
    private final JButton leaguePrizeRules = new JButton("Premiações…");
    private final JButton leagueParticipants = new JButton("Participantes…");
    private final CupEditorPanel cups;
    private final CupEditorPanel stateLeagues;
    private List<CareerRuleCompetition> leaguePrizeChoices = List.of();
    private JComponent playerTab;
    private final JLabel session = new JLabel("Nenhum save aberto");
    private final JButton reloadButton = new JButton("Recarregar save");
    private final JButton saveButton = new JButton("Salvar…");
    private final JButton undoButton = new JButton("Desfazer");
    private final JButton redoButton = new JButton("Refazer");
    private boolean pendingAppliedEdits;
    private final JLabel status = new JLabel("Abra um save .s22 para comecar.");
    private final List<TeamRow> teams = new ArrayList<>();
    private final List<PlayerRow> players = new ArrayList<>();
    private final List<CalendarRoundRow> calendarRounds = new ArrayList<>();
    private final RecordTable<TeamRow> teamTable = new RecordTable<>(TeamRow::id,
            team -> new Object[]{team.id(), team.name(), team.alias(), countryName(team.country()), team.division(),
                    team.level(), team.money(), team.reputation(), team.stadiumName()},
            "ID", "Time", "Apelido", "País", "Div.", "Nível", "Dinheiro", "Reputação", "Estádio");
    private final RecordTable<PlayerRow> playerTable = new RecordTable<>(PlayerRow::draftKey,
            player -> new Object[]{player.id(), player.name(), player.age(), player.overall(), player.extraAttributes().potential(),
                    PlayerPosition.fromCode(player.position()).getLabel(), PlayerSide.fromCode(player.side()).getLabel(),
                    player.energy(), countryName(player.country()),
                    (player.starLocal() ? "Local " : "") + (player.starGlobal() ? "Mundial" : "")},
            "ID", "Jogador", "Idade", "Força", "Potencial", "Posição", "Lado", "Energia", "País", "Estrelas");
    private final TeamEditorPanel teamEditor;
    private final PlayerEditorPanel playerEditor;
    private final LeagueRulesEditorPanel leagueRulesEditor;
    private final ManagerTablePanel managerTable = new ManagerTablePanel();
    private final StandingsTable standingTable = new StandingsTable(true);
    private final RecordTable<CountryRow> countryTable = new RecordTable<>(CountryRow::id, row -> new Object[]{
            row.id(), row.name(), row.group(), row.level(), row.divisionCount()
    }, "ID", "País", "Grupo", "Nível", "Divisões");
    private final RecordTable<CalendarRoundRow> calendarTable = new RecordTable<>(
            row -> new CalendarRoundKey(row.eventKey(), row.date()), row -> new Object[]{
            row.date(), row.competition(), row.country(), row.phase(), row.matchCount()
    }, "Data atual", "Competição", "País", "Rodada / fase", "Jogos");
    private final JLabel calendarHint = new JLabel("Selecione uma rodada futura para alterar a data.");
    private final SearchablePicker<CalendarCompetitionFilter> calendarCompetition = new SearchablePicker<>(
            "Pesquisar competição", CalendarCompetitionFilter::competitionKey, CalendarCompetitionFilter::label, item -> "");
    private final TeamPicker playerTeam = new TeamPicker("Pesquisar time do elenco");
    private final SearchField playerSearch = new SearchField("Pesquisar jogador por nome ou ID", 20);
    private final SearchablePicker<LeagueRow> leagueChoice = new SearchablePicker<>(
            "Pesquisar liga", LeagueRow::id, league -> league.name() + " (" + league.teamCount() + " times)", item -> "");
    private String selectedLeague;
    private final Map<String,JTextField> managerFields = fields("Nome", "Confianca diretoria", "Confianca torcida");
    private final TeamPicker managerTeam = new TeamPicker("Pesquisar time do técnico");
    private final JCheckBox human = new JCheckBox("Técnico humano");
    private final JButton saveManagerButton = new JButton("Salvar técnico");
    private final Map<String,JTextField> standingFields = fields("Pontos", "Vitorias", "Empates", "Derrotas", "Gols pro", "Gols contra");
    private final JTextField countryLevel = new JTextField(8);
    private final JSpinner calendarTargetDate = dayPicker();
    private Integer loadedRosterId;
    private JButton batchPlayersButton;
    private JButton batchTeamsButton;

    public SwingMainWindow(BrasfootPresenter presenter, LiveGamePort liveGame, boolean liveMode) {
        super(liveMode ? "Brasfoot Save Editor — Live" : "Brasfoot Save Editor");
        this.presenter = presenter;
        this.liveGame = liveGame;
        this.liveMode = liveMode;
        liveEditor = liveMode ? new LiveEditorPanel(this, liveGame, presenter, this::openLiveCareer) : null;
        if (liveMode) {
            session.setText("Nenhuma carreira conectada");
            status.setText("Conecte ao Brasfoot para editar a carreira aberta.");
        }
        transfers = new TransferPanel(presenter, aiMarketRules);
        aiMarketRules.addActionListener(event -> openAiTransferRules());
        leaguePrizeRules.addActionListener(event -> openLeaguePrizes());
        leagueParticipants.addActionListener(event -> {
            if (selectedLeague == null) return;
            try {
                openParticipants(presenter.leaguePrizeCompetitionId(selectedLeague));
            } catch (RuntimeException error) {
                showError("Falha ao abrir participantes da liga", error.getMessage());
            }
        });
        cups = new CupEditorPanel("Copa", "Pesquisar copa…", "Premiações e formato…", presenter::renameCup,
                cup -> openCompetitionPrizes(List.of(cup), "Premiações da copa"), cup -> openParticipants(cup.id()));
        stateLeagues = new CupEditorPanel("Estadual", "Pesquisar estadual…", "Premiações…", presenter::renameCup,
                league -> openCompetitionPrizes(List.of(league), "Premiações do estadual"), null);
        updateRuleControls();
        teamEditor = new TeamEditorPanel(presenter);
        playerEditor = new PlayerEditorPanel(presenter, liveMode ? this::setPlayerOverallFrozen : null);
        leagueRulesEditor = new LeagueRulesEditorPanel(presenter);
        presenter.attach(this);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                if (confirmLeavingChanges("Fechar o editor")) dispose();
            }
        });
        setMinimumSize(new Dimension(980, 560));
        setSize(1240, 680);
        setLocationRelativeTo(null);
        buildUi();
    }

    private void buildUi() {
        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton libraryButton = new JButton("Selecionar Brasfoot"), openButton = new JButton("Abrir save");
        libraryButton.addActionListener(e -> selectLibrary());
        openButton.addActionListener(e -> openSave());
        reloadButton.addActionListener(e -> {
            if (confirmLeavingChanges("Recarregar save")) presenter.reloadSave();
        });
        saveButton.addActionListener(e -> chooseSaveMode());
        undoButton.addActionListener(e -> presenter.undo());
        redoButton.addActionListener(e -> presenter.redo());
        saveButton.setEnabled(false);
        reloadButton.setEnabled(false);
        undoButton.setEnabled(false);
        redoButton.setEnabled(false);
        undoButton.setToolTipText("Desfazer a última edição aplicada");
        redoButton.setToolTipText("Refazer a edição desfeita");
        if (liveMode) {
            JButton connect = new JButton("Conectar ao Brasfoot");
            connect.addActionListener(event -> connectLive());
            toolbar.add(connect);
        } else {
            toolbar.add(libraryButton);
            toolbar.add(openButton);
            toolbar.add(reloadButton);
        }
        toolbar.add(saveButton);
        toolbar.add(undoButton);
        toolbar.add(redoButton);
        JPanel header = new JPanel(new BorderLayout(4, 0));
        header.add(toolbar, BorderLayout.WEST);
        header.add(session, BorderLayout.CENTER);
        int shortcut = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bindHistoryShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut), "undoSaveEdit", undoButton);
        bindHistoryShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_Y, shortcut), "redoSaveEdit", redoButton);
        bindHistoryShortcut(KeyStroke.getKeyStroke(KeyEvent.VK_Z, shortcut | InputEvent.SHIFT_DOWN_MASK),
                "redoSaveEdit", redoButton);
        playerTab = playerTab();
        tabs.addTab("Times", teamTab());
        tabs.addTab("Jogadores", playerTab);
        tabs.addTab("Técnicos", managerTab());
        tabs.addTab("Transferências", transfers);
        tabs.addTab("Ligas", leaguesTab());
        tabs.addTab("Copas", new JScrollPane(cups));
        tabs.addTab("Paises", countryTab());
        tabs.addTab("Calendario", calendarTab());
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == transfers) transfers.refreshRosters();
        });
        JPanel root = new JPanel(new BorderLayout(6,6)); root.setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        root.add(header, BorderLayout.NORTH); root.add(tabs, BorderLayout.CENTER); root.add(status, BorderLayout.SOUTH); setContentPane(root);
    }

    void connectLive() {
        if (confirmLeavingChanges("Conectar ao Brasfoot")) liveEditor.open();
    }

    private void openLiveCareer(LiveEditorPanel.Capture capture) {
        presenter.showLiveCareer(capture.prepared());
        liveConnection = capture.connection();
        liveFingerprint = capture.fingerprint();
        liveOriginalSave = capture.originalSave();
        updateRuleControls();
        session.setText(liveOriginalSave == null ? "Carreira capturada · PID " + liveConnection.pid()
                : "Carreira ao vivo · " + liveOriginalSave.getFileName());
        session.setToolTipText(liveOriginalSave == null ? capture.prepared().library().toString() : liveOriginalSave.toString());
        showStatus(capture.rulesWarning() == null ? "Carreira aberta para edição."
                : "Carreira aberta. Falha ao restaurar regras: " + capture.rulesWarning());
    }

    private void setPlayerOverallFrozen(boolean frozen) {
        PlayerRow player = playerTable.selectedRecord();
        var connection = liveConnection;
        Path original = liveOriginalSave;
        if (player == null || connection == null || freezeInProgress || loadedRosterId == null) return;
        if (original == null) {
            showStatus("Salve a carreira no Brasfoot e reconecte o editor para congelar a força.");
            return;
        }
        var target = new LivePlayerChange.Target(loadedRosterId, player.id(), player.name());
        freezeInProgress = true;
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception {
                return liveGame.setOverallFrozen(connection.jdk(), connection.pid(), original, target, frozen);
            }

            @Override protected void done() {
                freezeInProgress = false;
                try {
                    int value = get();
                    if (!Objects.equals(connection, liveConnection) || !Objects.equals(original, liveOriginalSave)) return;
                    showStatus(frozen ? "Força de " + player.name() + " congelada em " + value + "."
                            : "Força de " + player.name() + " descongelada.");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    showError("Falha ao atualizar congelamento", error.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void bindHistoryShortcut(KeyStroke key, String action, JButton button) {
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, action);
        getRootPane().getActionMap().put(action, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (button.isEnabled()) button.doClick(0);
            }
        });
    }

    private JComponent teamTab() {
        SearchField filter = new SearchField("Pesquisar time por nome, ID, apelido, país ou estádio", 24);
        filter.onSearch(() -> {
            var query = filter.matcher();
            teamTable.filter(team -> query.test(TeamPicker.searchText(team)));
        });
        batchTeamsButton = new JButton("Edição em lote…");
        batchTeamsButton.setEnabled(false);
        batchTeamsButton.addActionListener(e -> showBatchTeamEditor());
        JButton viewPlayers = new JButton("Ver jogadores também");
        viewPlayers.setEnabled(false);
        viewPlayers.addActionListener(e -> openRoster(teamTable.selectedRecord()));
        teamTable.onSelection(team -> {
            viewPlayers.setEnabled(team != null);
            teamEditor.showRecord(team == null ? null : team.id(), team);
        });
        teamTable.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 1) {
                    openRoster(teamTable.recordAt(teamTable.rowAtPoint(event.getPoint())));
                }
            }
        });
        teamTable.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openRoster");
        teamTable.getActionMap().put("openRoster", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { viewPlayers.doClick(0); }
        });
        configureColumns(teamTable, 42, 145, 100, 84, 42, 52, 86, 83, 135);
        return editSplit(tablePanel(filter, teamTable, viewPlayers, batchTeamsButton), teamEditor);
    }

    private void openRoster(TeamRow team) {
        if (team == null) return;
        if (!Objects.equals(loadedRosterId, team.id())) presenter.loadPlayers(team.id());
        if (Objects.equals(loadedRosterId, team.id())) tabs.setSelectedComponent(playerTab);
    }

    private void showBatchTeamEditor() {
        if (teams.isEmpty()) return;
        JTextField money = new JTextField();
        JTextField stadium = new JTextField();
        NumericSpinner level = new NumericSpinner("Nível", -1, -1, 100);
        JComboBox<String> rep = new JComboBox<>(); rep.addItem("Manter reputação");
        for (TeamReputation value : TeamReputation.values()) rep.addItem(value.name());
        JComboBox<TeamPlayStyle> batchStyle = new JComboBox<>();
        batchStyle.addItem(null);
        Arrays.stream(TeamPlayStyle.values()).filter(value -> presenter.supportsRealBrasfootTactics() || value.getCode() <= 2)
                .forEach(batchStyle::addItem);
        batchStyle.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
                super.getListCellRendererComponent(list,value,index,selected,focus);
                setText(value instanceof TeamPlayStyle tactic ? tactic.getDisplayName() : "Manter estilo atual"); return this;
            }
        });
        JPanel editor = new JPanel(new GridLayout(0, 2, 6, 6));
        editor.add(new JLabel("Dinheiro (vazio mantém)")); editor.add(money);
        editor.add(new JLabel("Reputação")); editor.add(rep);
        editor.add(new JLabel("Estádio (vazio mantém)")); editor.add(stadium);
        editor.add(new JLabel("Nível (-1 mantém)")); editor.add(level);
        editor.add(new JLabel("Estilo de jogo")); editor.add(batchStyle);
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.add(editor, BorderLayout.NORTH);
        String apply = "Aplicar alterações";
        Object[] options = {apply, "Cancelar"};
        JOptionPane pane = new JOptionPane(content, JOptionPane.PLAIN_MESSAGE,
                JOptionPane.DEFAULT_OPTION, null, options, apply);
        JPanel presets = new JPanel(new GridLayout(1, 3, 6, 0));
        for (TeamBatchAction action : TeamBatchAction.values()) {
            JButton button = new JButton(action.label + "...");
            button.addActionListener(e -> pane.setValue(action));
            presets.add(button);
        }
        content.add(presets, BorderLayout.SOUTH);
        JDialog dialog = pane.createDialog(this, "Edição em lote — todos os times");
        dialog.setVisible(true);
        dialog.dispose();

        if (apply.equals(pane.getValue())) {
            try {
                int levelValue = level.readInt(false);
                presenter.batchUpdateAllTeams(money.getText().isBlank() ? null : Long.valueOf(money.getText()),
                        "Manter reputação".equals(rep.getSelectedItem()) ? null : TeamReputation.valueOf((String) rep.getSelectedItem()),
                        stadium.getText().isBlank() ? null : stadium.getText(), levelValue < 0 ? null : levelValue,
                        batchStyle.getSelectedItem() instanceof TeamPlayStyle selected ? selected.getCode() : null);
            } catch (Exception ex) { showError("Dados inválidos", ex.getMessage()); }
        } else if (pane.getValue() instanceof TeamBatchAction action) {
            confirmTeamBatchAction(action);
        }
    }

    private void confirmTeamBatchAction(TeamBatchAction action) {
        JPanel editor = new JPanel(new BorderLayout(0, 8));
        JComboBox<Integer> country = new JComboBox<>();
        if (action == TeamBatchAction.DESTROY_COUNTRY) {
            List<Integer> available = teams.stream().map(TeamRow::country).filter(Objects::nonNull)
                    .distinct().sorted(Comparator.comparing(SwingMainWindow::countryName)).toList();
            if (available.isEmpty()) {
                showError(action.label, "Nenhum país encontrado nos times deste save.");
                return;
            }
            country.setModel(new DefaultComboBoxModel<>(available.toArray(Integer[]::new)));
            country.setRenderer(enumRenderer(SwingMainWindow::countryName));
            Set<Integer> humanIds = presenter.humanManagedTeamIds();
            TeamRow selected = teamTable.recordAt(teamTable.getSelectedRow());
            Integer preferredCountry = selected == null ? null : selected.country();
            if (selected == null || !humanIds.contains(selected.id()) || preferredCountry == null) {
                preferredCountry = teams.stream().filter(team -> humanIds.contains(team.id()))
                        .map(TeamRow::country).filter(Objects::nonNull).findFirst().orElse(preferredCountry);
            }
            if (preferredCountry != null) country.setSelectedItem(preferredCountry);
            JPanel countryForm = new JPanel(new GridBagLayout());
            addRow(countryForm, "País", country);
            editor.add(countryForm, BorderLayout.NORTH);
        }
        editor.add(new JLabel("A ação deve afetar os times controlados por técnicos humanos?"), BorderLayout.CENTER);
        Object[] options = {"Preservar times humanos", "Incluir times humanos", "Cancelar"};
        int choice = JOptionPane.showOptionDialog(this, editor, action.label,
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[2]);
        if (choice != 0 && choice != 1) return;
        boolean preserveHumans = choice == 0;
        switch (action) {
            case DESTROY_ALL -> presenter.destroyTeams(preserveHumans);
            case DESTROY_COUNTRY -> presenter.destroyTeamsInCountry((Integer) country.getSelectedItem(), preserveHumans);
            case IMPROVE_ALL -> presenter.improveTeams(preserveHumans);
        }
    }

    private enum TeamBatchAction {
        DESTROY_ALL("Destruir todos"),
        DESTROY_COUNTRY("Destruir todos do país"),
        IMPROVE_ALL("Melhorar todos");

        private final String label;

        TeamBatchAction(String label) { this.label = label; }
    }
    private JComponent playerTab() {
        playerTeam.onSelection(team -> {
            if (team == null) {
                clearRoster();
            } else if (!Objects.equals(loadedRosterId, team.id())) {
                presenter.loadPlayers(team.id());
                if (!Objects.equals(loadedRosterId, team.id())) playerTeam.selectByKey(loadedRosterId);
            }
        });
        batchPlayersButton = new JButton("Edição em lote…");
        batchPlayersButton.addActionListener(e -> showBatchPlayerEditor());
        batchPlayersButton.setEnabled(false);
        playerTable.onSelection(player -> playerEditor.showRecord(
                player == null ? null : new PlayerEditorPanel.Key(loadedRosterId, player.draftKey()), player));
        playerSearch.onSearch(() -> {
            var query = playerSearch.matcher();
            playerTable.filter(player -> query.test(player.name() + " " + player.id()));
        });
        JPanel filters = new JPanel(new GridLayout(1, 2, 6, 0));
        filters.add(playerTeam);
        filters.add(playerSearch);
        configureColumns(playerTable, 42, 175, 48, 48, 68, 74, 60, 63, 92, 75);
        return editSplit(tablePanel(filters, playerTable, batchPlayersButton), playerEditor);
    }

    private void clearRoster() {
        loadedRosterId = null;
        players.clear();
        playerTable.setRows(List.of(), true);
        batchPlayersButton.setEnabled(false);
    }

    private void showBatchPlayerEditor() {
        TeamRow team = playerTeam.selection();
        if (team == null || players.isEmpty()) {
            showError("Edição em lote", "Escolha um time com jogadores carregados.");
            return;
        }
        Map<String, NumericSpinner> values = new LinkedHashMap<>();
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createTitledBorder("Deixe -1 para manter o valor atual"));
        addBatchSpinner(form, values, "Idade", -1, 50);
        addBatchSpinner(form, values, "Força", -1, Player.MAX_OVERALL);
        addBatchSpinner(form, values, "Energia", -1, 100);
        addBatchSpinner(form, values, "Goleiro", -1, 100);
        addBatchSpinner(form, values, "Velocidade", -1, 100);
        addBatchSpinner(form, values, "Técnica", -1, 100);
        addBatchSpinner(form, values, "Passe", -1, 100);
        addBatchSpinner(form, values, "Desarme", -1, 100);
        addBatchSpinner(form, values, "Armação", -1, 100);
        addBatchSpinner(form, values, "Finalização", -1, 100);

        JComboBox<String> position = new JComboBox<>();
        position.addItem("Manter posição");
        Arrays.stream(PlayerPosition.values()).map(PlayerPosition::getLabel).forEach(position::addItem);
        JComboBox<String> localStar = triStateChoice();
        JComboBox<String> globalStar = triStateChoice();
        JComboBox<Country> batchCountry = new JComboBox<>();
        batchCountry.addItem(null);
        Arrays.stream(Country.values()).forEach(batchCountry::addItem);
        batchCountry.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
                super.getListCellRendererComponent(list,value,index,selected,focus);
                setText(value instanceof Country c ? c.getName() : "Manter país"); return this;
            }
        });
        addRow(form, "País", batchCountry);
        addRow(form, "Posição", position);
        addRow(form, "Estrela local", localStar);
        addRow(form, "Estrela mundial", globalStar);

        int result = JOptionPane.showConfirmDialog(this, new JScrollPane(form),
                "Edição em lote — " + team.name() + " (" + players.size() + " jogadores)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        try {
            int age = batchValue(values, "Idade");
            if (age >= 0 && age < 15) {
                showError("Edição em lote", "A idade precisa ser -1 (manter) ou estar entre 15 e 50.");
                return;
            }
            Integer positionCode = position.getSelectedIndex() == 0 ? null : position.getSelectedIndex() - 1;
            presenter.batchUpdatePlayers(team.id(), nullableBatchValue(values, "Idade"),
                    nullableBatchValue(values, "Força"), positionCode,
                    nullableBatchValue(values, "Energia"), batchCountry.getSelectedItem() instanceof Country c ? c.getId() : null,
                    nullableBatchValue(values, "Goleiro"), nullableBatchValue(values, "Velocidade"),
                    nullableBatchValue(values, "Técnica"), nullableBatchValue(values, "Passe"),
                    nullableBatchValue(values, "Desarme"), nullableBatchValue(values, "Armação"),
                    nullableBatchValue(values, "Finalização"), triStateValue(localStar), triStateValue(globalStar));
        } catch (IllegalArgumentException ex) {
            showError("Edição em lote", ex.getMessage());
        }
    }

    private void addBatchSpinner(JPanel panel, Map<String, NumericSpinner> values, String name, int minimum, int maximum) {
        NumericSpinner spinner = new NumericSpinner(name, -1, minimum, maximum);
        values.put(name, spinner);
        addRow(panel, name, spinner);
    }

    private JComboBox<String> triStateChoice() {
        return new JComboBox<>(new String[]{"Manter", "Sim", "Não"});
    }

    private static Boolean triStateValue(JComboBox<String> choice) {
        return switch (choice.getSelectedIndex()) {
            case 1 -> true;
            case 2 -> false;
            default -> null;
        };
    }

    private static int batchValue(Map<String, NumericSpinner> values, String name) {
        return values.get(name).readInt(false);
    }

    private static Integer nullableBatchValue(Map<String, NumericSpinner> values, String name) {
        int value = batchValue(values, name);
        return value < 0 ? null : value;
    }
    private JSplitPane managerTab() {
        managerTeam.setToolTipText("Se os dois técnicos já têm clube, eles trocam de clube. O destino precisa estar livre ou sob controle do computador.");
        JPanel editor = form("Editor do técnico", managerFields);
        addRow(editor, "Time", managerTeam);
        addRow(editor, "", human);
        saveManagerButton.addActionListener(e -> saveManager());
        addFormFooter(editor, saveManagerButton);
        managerTable.onSelection(row -> loadManagerForm());
        loadManagerForm();
        return editSplit(managerTable, new JScrollPane(editor));
    }

    private JSplitPane leaguesTab() {
        leagueChoice.onSelection(league -> {
            if (league == null) clearLeagueTable();
            else if (!Objects.equals(selectedLeague, league.id())) {
                clearLeagueTable();
                presenter.loadLeagueTable(league.id());
            }
        });
        JPanel editor = form("Editar classificação", standingFields);
        JButton save = new JButton("Salvar linha");
        save.setEnabled(false);
        save.addActionListener(e -> saveStanding());
        addFormFooter(editor, save);
        standingTable.onSelection(row -> {
            loadStandingForm(row);
            save.setEnabled(row != null);
        });
        loadStandingForm(null);
        JTabbedPane details = new JTabbedPane();
        details.addTab("Classificação", new JScrollPane(editor));
        details.addTab("Regulamento", leagueRulesEditor);
        details.addTab("Estaduais", new JScrollPane(stateLeagues));
        JPanel filter = new JPanel(new BorderLayout(6, 0));
        filter.add(leagueChoice, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        actions.add(leagueParticipants);
        actions.add(leaguePrizeRules);
        filter.add(actions, BorderLayout.EAST);
        return editSplit(tablePanel(filter, standingTable), details);
    }

    private void openAiTransferRules() {
        var target = ruleTarget();
        if (target == null || !target.editable()) return;
        editCareerRules(target, rules -> {
            JCheckBox block = new JCheckBox("Bloquear compras e empréstimos entre clubes da IA", rules.blockAiTransfers());
            JPanel form = new JPanel(new BorderLayout(0, 8));
            form.add(block, BorderLayout.NORTH);
            if (!target.live()) form.add(new JLabel("A regra será ativada ao conectar esta carreira no Live Editor."), BorderLayout.SOUTH);
            int choice = JOptionPane.showConfirmDialog(this, form, "Mercado da IA",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            return choice == JOptionPane.OK_OPTION
                    ? new CareerRules(block.isSelected(), rules.singleFinals(), rules.prizes(), rules.participants()) : null;
        });
    }

    private void openLeaguePrizes() {
        try {
            String id = selectedLeague == null ? null : presenter.leaguePrizeCompetitionId(selectedLeague);
            var selected = leaguePrizeChoices.stream().filter(competition -> competition.id().equals(id)).toList();
            openCompetitionPrizes(selected.isEmpty() ? leaguePrizeChoices : selected, "Premiações da liga");
        } catch (RuntimeException error) {
            showError("Falha ao abrir premiações da liga", error.getMessage());
        }
    }

    private void openParticipants(String id) {
        RuleTarget target = ruleTarget();
        if (target == null || !target.editable()) return;
        try {
            var competition = presenter.competitionParticipants(id);
            readCareerRules(target, rules -> {
                String key = competition.profileKey();
                var saved = rules.participants().get(key);
                if (saved != null && saved.year() != competition.year()) saved = null;
                var editor = new CompetitionParticipantsPanel(competition, participantEdits.current(key, saved));
                JPanel form = new JPanel(new BorderLayout(0, 8));
                form.add(editor, BorderLayout.CENTER);
                form.add(new JLabel(target.live() ? "Use Salvar na janela principal para gravar o plano."
                        : "Grave o plano em Salvar e conecte o Live Editor antes da virada."), BorderLayout.SOUTH);
                String title = competition.name() + " · Participantes de " + competition.year();
                Object[] choices = {"Aplicar", "Cancelar"};
                while (JOptionPane.showOptionDialog(this, form, title, JOptionPane.DEFAULT_OPTION,
                        JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]) == 0) {
                    var plan = editor.plan();
                    try {
                        presenter.validateParticipants(id, plan);
                        participantEdits.stage(competition, saved, plan);
                        if (!participantEdits.isEmpty()) showStatus("Plano de participantes pendente. Clique em Salvar para gravar.");
                        else if (saved != null) showStatus("O plano de participantes já está salvo para " + saved.year() + ".");
                        else showStatus("Carreira aberta para edição.");
                        return false;
                    } catch (IllegalArgumentException error) {
                        showError("Ajuste de participantes", error.getMessage());
                    }
                }
                showStatus(participantEdits.isEmpty() ? "Carreira aberta para edição."
                        : "Plano de participantes pendente. Clique em Salvar para gravar.");
                return false;
            });
        } catch (RuntimeException error) {
            showError("Falha ao abrir participantes", error.getMessage());
        }
    }

    private void openCompetitionPrizes(List<CareerRuleCompetition> competitions, String title) {
        var target = ruleTarget();
        if (target == null || competitions.isEmpty()) return;
        editCareerRules(target, rules -> {
            String hint = target.live() ? null : target.editable()
                    ? "Valores-base do motor. As regras salvas entram em vigor ao conectar no Live Editor."
                    : "Valores-base do motor. Abra a carreira .s22 para salvar regras.";
            var panel = new CompetitionPrizesPanel(competitions, rules, target.editable(), hint, competition ->
                    target.live()
                            ? liveGame.readDefaultPrizes(target.connection().jdk(), target.connection().pid(),
                                    target.save(), competition)
                            : presenter.defaultPrizes(competition));
            if (!target.editable()) {
                JOptionPane.showMessageDialog(this, panel, title, JOptionPane.PLAIN_MESSAGE);
                return null;
            }
            int choice = JOptionPane.showConfirmDialog(this, panel, title,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            return choice == JOptionPane.OK_OPTION ? panel.rules() : null;
        });
    }

    private void editCareerRules(RuleTarget target, Function<CareerRules, CareerRules> edit) {
        readCareerRules(target, before -> {
            CareerRules updated = edit.apply(before);
            if (updated != null && !updated.equals(before) && target.equals(ruleTarget())) {
                writeCareerRules(target, updated);
                return true;
            }
            showStatus("Carreira aberta para edição.");
            return false;
        });
    }

    private void readCareerRules(RuleTarget target, Function<CareerRules, Boolean> review) {
        setRulesBusy(true);
        showStatus("Lendo regras da carreira…");
        new SwingWorker<CareerRules, Void>() {
            @Override protected CareerRules doInBackground() throws Exception {
                if (!target.editable()) return new CareerRules(false, Set.of(), Map.of());
                return target.live() ? liveGame.readCareerRules(target.connection().jdk(), target.connection().pid(), target.save())
                        : CareerRules.fromProfile(CareerRuleProfile.load(target.save()));
            }

            @Override protected void done() {
                boolean writing = false;
                try {
                    if (!target.equals(ruleTarget())) return;
                    writing = review.apply(get());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    showError("Falha ao ler regras da carreira", error.getCause().getMessage());
                } catch (RuntimeException error) {
                    showError("Dados do regulamento", error.getMessage());
                } finally {
                    if (!writing) setRulesBusy(false);
                }
            }
        }.execute();
    }

    private void writeCareerRules(RuleTarget target, CareerRules rules) {
        showStatus(target.live() ? "Aplicando regras da carreira…" : "Salvando regras da carreira…");
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                if (target.live()) {
                    liveGame.writeCareerRules(target.connection().jdk(), target.connection().pid(), target.save(), rules);
                } else {
                    var profile = new Properties();
                    rules.writeTo(profile);
                    CareerRuleProfile.save(target.save(), profile);
                }
                return null;
            }

            @Override protected void done() {
                setRulesBusy(false);
                if (!target.equals(ruleTarget())) return;
                try {
                    get();
                    showStatus(target.live() ? "Regras da carreira gravadas e ativas no Brasfoot."
                            : "Regras gravadas. Serão ativadas ao conectar esta carreira no Live Editor.");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    showError("Falha ao gravar regras da carreira", error.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void setRulesBusy(boolean busy) {
        rulesBusy = busy;
        updateRuleControls();
    }

    private void updateRuleControls() {
        RuleTarget target = ruleTarget();
        boolean available = !rulesBusy && target != null;
        aiMarketRules.setEnabled(available && target.editable());
        leaguePrizeRules.setEnabled(available && !leaguePrizeChoices.isEmpty());
        leagueParticipants.setEnabled(available && target.editable() && selectedLeague != null);
        cups.setPrizesAvailable(available);
        cups.setParticipantsAvailable(available && target.editable());
        stateLeagues.setPrizesAvailable(available);
    }

    private RuleTarget ruleTarget() {
        if (liveMode) return liveConnection == null || liveOriginalSave == null ? null : new RuleTarget(liveConnection, liveOriginalSave);
        return openedSave == null ? null : new RuleTarget(null, openedSave);
    }

    private record RuleTarget(LiveEditorPanel.Connection connection, Path save) {
        boolean live() { return connection != null; }
        boolean editable() { return live() || save.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".s22"); }
    }

    static JSpinner dayPicker() {
        var picker = new JSpinner(new SpinnerDateModel(new Date(), null, null, Calendar.DAY_OF_MONTH));
        var dateEditor = new JSpinner.DateEditor(picker, "dd/MM/yyyy");
        dateEditor.getFormat().setLenient(false);
        dateEditor.getTextField().setFocusLostBehavior(JFormattedTextField.PERSIST);
        picker.setEditor(dateEditor);
        return picker;
    }

    private JPanel calendarTab() {
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JLabel competitionLabel = new JLabel("Competição");
        competitionLabel.setLabelFor(calendarCompetition);
        controls.add(competitionLabel);
        controls.add(calendarCompetition);
        controls.add(new JLabel("Nova data")); controls.add(calendarTargetDate);
        JButton move = new JButton("Mover rodada selecionada");
        move.addActionListener(e -> {
            CalendarRoundRow row = calendarTable.selectedRecord();
            if (row == null) { showError("Calendário", "Selecione uma rodada."); return; }
            try {
                calendarTargetDate.commitEdit();
                LocalDate target = ((Date) calendarTargetDate.getValue()).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
                if (presenter.calendarMoveHasHumanNationalTournamentConflict(
                    row.eventKey(), row.date(), target)) {
                    int answer = JOptionPane.showConfirmDialog(this,
                            "A nova data terá partidas de um clube e de uma seleção sob controle humano.\n\n"
                                    + "O Brasfoot pode apresentar um comportamento inesperado e permitir controlar "
                                    + "apenas uma das partidas. Deseja mover a rodada para essa data?",
                            "Possível conflito com jogo da seleção",
                            JOptionPane.YES_NO_OPTION,
                            JOptionPane.WARNING_MESSAGE);
                    if (answer != JOptionPane.YES_OPTION) return;
                }
                presenter.moveCalendarRound(row.eventKey(), row.date(), target);
            } catch (java.text.ParseException ex) {
                showError("Calendário", "Informe uma data no formato dia/mês/ano.");
            } catch (RuntimeException ex) {
                showError("Calendario", ex.getMessage());
            }
        });
        controls.add(move);
        JPanel top = new JPanel(new BorderLayout()); top.add(calendarHint, BorderLayout.NORTH); top.add(controls, BorderLayout.SOUTH);
        calendarTable.onSelection(row -> {
            move.setEnabled(row != null);
            if (row != null) {
                calendarTargetDate.setValue(Date.from(row.date().atStartOfDay(ZoneId.systemDefault()).toInstant()));
            }
        });
        move.setEnabled(false);
        calendarCompetition.onSelection(filter -> renderCalendarRows(true));
        return tablePanel(top, calendarTable);
    }

    private JSplitPane countryTab() {
        JPanel editor = form("Editor do país", Map.of("Nível", countryLevel));
        JButton save = new JButton("Salvar país");
        save.setEnabled(false);
        save.addActionListener(e -> saveCountry());
        addFormFooter(editor, save);
        countryTable.onSelection(row -> {
            save.setEnabled(row != null);
            countryLevel.setEnabled(row != null);
            countryLevel.setText(row == null ? "" : Integer.toString(row.level()));
        });
        countryLevel.setEnabled(false);
        return editSplit(tablePanel(null, countryTable), new JScrollPane(editor));
    }

    @Override public void showSessionOpened(String id, Path path) {
        openedSave = path;
        session.setText("Sessão " + id + " - " + path);
        session.setToolTipText(session.getText());
        resetSessionViews();
        saveButton.setEnabled(true);
        reloadButton.setEnabled(true);
        showStatus("Save aberto.");
    }

    @Override public void showSessionClosed() {
        openedSave = null;
        liveConnection = null;
        liveOriginalSave = null;
        session.setText("Nenhum save aberto");
        session.setToolTipText(null);
        resetSessionViews();
        saveButton.setEnabled(false);
        reloadButton.setEnabled(false);
    }

    @Override public void showEditHistory(SaveEdit.HistoryStatus history) {
        undoButton.setEnabled(history.canUndo());
        redoButton.setEnabled(history.canRedo());
        pendingAppliedEdits = history.pending();
    }

    private void resetSessionViews() {
        participantEdits.clear();
        teamEditor.clear();
        playerEditor.clear();
        leagueRulesEditor.clear();
        teams.clear();
        teamTable.setRows(List.of(), true);
        playerTeam.setItems(List.of());
        clearRoster();
        playerSearch.setText("");
        batchTeamsButton.setEnabled(false);
        managerTable.setManagers(List.of());
        managerTeam.setItems(List.of());
        managerTable.setTeams(List.of());
        transfers.clear();
        showLeagues(List.of());
        showRuleCompetitions(List.of());
        showCountries(List.of());
        showCalendar(List.of());
    }

    @Override public void showSaveWritten(Path path){showStatus("Save salvo em "+path);JOptionPane.showMessageDialog(this,"Save salvo em:\n"+path,"Save salvo",JOptionPane.INFORMATION_MESSAGE);}

    @Override public void showTeams(List<TeamRow> rows) {
        teams.clear();
        teams.addAll(rows);
        teamTable.setRows(rows, false);
        batchTeamsButton.setEnabled(!teams.isEmpty());
        playerTeam.setItems(rows);
        managerTeam.setItems(rows);
        managerTable.setTeams(rows);
        transfers.setTeams(rows);
        loadManagerForm();
        if (playerTeam.selection() != null) presenter.loadPlayers(playerTeam.selection().id());
        else if (loadedRosterId != null) clearRoster();
    }

    @Override public void showPlayers(int teamId, List<PlayerRow> rows) {
        boolean newRoster = !Objects.equals(teamId, loadedRosterId);
        loadedRosterId = teamId;
        if (newRoster) playerTeam.selectByKey(teamId);
        players.clear();
        players.addAll(rows);
        playerTable.setRows(rows, newRoster);
        batchPlayersButton.setEnabled(!rows.isEmpty());
    }

    @Override public void showManagers(List<ManagerRow> rows) {
        managerTable.setManagers(rows);
        transfers.setManagers(rows);
    }
    @Override public void showLeagues(List<LeagueRow> rows) {
        leagueChoice.setItems(rows);
        LeagueRow selected = leagueChoice.selection();
        if (selected == null && !rows.isEmpty()) {
            selected = rows.get(0);
            leagueChoice.setSelection(selected);
        }
        if (selected == null) clearLeagueTable();
        else presenter.loadLeagueTable(selected.id());
    }

    @Override public void showRuleCompetitions(List<CareerRuleCompetition> competitions) {
        leaguePrizeChoices = competitions.stream().filter(competition -> competition.kind() == 1).toList();
        cups.setCompetitions(competitions.stream().filter(CareerRuleCompetition::cup).toList());
        stateLeagues.setCompetitions(competitions.stream().filter(competition -> competition.kind() == 3).toList());
        updateRuleControls();
    }

    @Override public void showLeagueTable(String id, List<LeagueTableRow> rows) {
        boolean newLeague = !Objects.equals(selectedLeague, id);
        selectedLeague = id;
        updateRuleControls();
        standingTable.setRows(rows, newLeague);
    }

    @Override public void showLeagueRules(String id, LeagueRules rules) {
        if (Objects.equals(selectedLeague, id)) leagueRulesEditor.showRecord(rules == null ? null : id, rules);
    }

    private void clearLeagueTable() {
        selectedLeague = null;
        updateRuleControls();
        standingTable.setRows(List.of(), true);
        leagueRulesEditor.showRecord(null, null);
    }

    @Override public void showCountries(List<CountryRow> rows) {
        countryTable.setRows(rows, rows.isEmpty());
    }

    @Override public void showCalendar(List<CalendarRoundRow> rows) {
        calendarRounds.clear();
        calendarRounds.addAll(rows);
        CalendarCompetitionFilter all = new CalendarCompetitionFilter(null, "Todas as competições");
        Map<String, CalendarCompetitionFilter> choices = new LinkedHashMap<>();
        for (CalendarRoundRow row : rows) {
            String label = row.country() == null ? row.competition() : row.competition() + " · " + row.country();
            choices.putIfAbsent(row.competitionKey(), new CalendarCompetitionFilter(row.competitionKey(), label));
        }
        List<CalendarCompetitionFilter> filters = new ArrayList<>(choices.values());
        filters.add(all);
        calendarCompetition.setItems(rows.isEmpty() ? List.of() : filters);
        if (!rows.isEmpty() && calendarCompetition.selection() == null) calendarCompetition.setSelection(all);
        renderCalendarRows(rows.isEmpty());
    }

    private void renderCalendarRows(boolean newFilter) {
        CalendarCompetitionFilter filter = calendarCompetition.selection();
        List<CalendarRoundRow> visible = calendarRounds.stream().filter(row -> filter == null
                || filter.competitionKey() == null || filter.competitionKey().equals(row.competitionKey())).toList();
        calendarTable.setRows(visible, newFilter);
        int count = visible.size();
        calendarHint.setText(switch (count) {
            case 0 -> "Nenhuma rodada ou fase futura encontrada.";
            case 1 -> "1 data editável.";
            default -> count + " datas editáveis.";
        });
    }
    @Override public void showStatus(String message){status.setText(message);}
    @Override public void showError(String title,String message){status.setText(message);JOptionPane.showMessageDialog(this,message,title,JOptionPane.ERROR_MESSAGE);}

    @Override
    public boolean confirmGameBackup(Path savePath, Path backupPath) {
        String message = "O editor não conseguiu ler " + savePath.getFileName() + ".\n"
                + "Abrir uma cópia do backup " + backupPath.getFileName() + "?\n"
                + "A cópia pode corresponder a um ponto anterior da carreira.";
        Object[] options = {"Abrir cópia do backup", "Cancelar"};
        return JOptionPane.showOptionDialog(this, message, "Backup do Brasfoot", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[0]) == 0;
    }

    private void loadManagerForm() {
        ManagerRow manager = managerTable.selectedManager();
        boolean selected = manager != null;
        managerFields.values().forEach(field -> field.setEnabled(selected));
        managerTeam.setEnabled(selected);
        human.setEnabled(selected);
        saveManagerButton.setEnabled(selected);
        put(managerFields, "Nome", selected ? manager.name() : null);
        put(managerFields, "Confianca diretoria", selected ? manager.confidenceBoard() : null);
        put(managerFields, "Confianca torcida", selected ? manager.confidenceFans() : null);
        human.setSelected(selected && Boolean.TRUE.equals(manager.human()));
        managerTeam.selectByKey(selected ? manager.teamId() : null);
    }
    private void loadStandingForm(LeagueTableRow row) {
        for (JTextField field : standingFields.values()) field.setEnabled(row != null);
        put(standingFields, "Pontos", row == null ? null : row.points());
        put(standingFields, "Vitorias", row == null ? null : row.wins());
        put(standingFields, "Empates", row == null ? null : row.draws());
        put(standingFields, "Derrotas", row == null ? null : row.losses());
        put(standingFields, "Gols pro", row == null ? null : row.goalsFor());
        put(standingFields, "Gols contra", row == null ? null : row.goalsAgainst());
    }

    private void saveManager() {
        ManagerRow manager = managerTable.selectedManager();
        if (manager == null) return;
        TeamRow team = managerTeam.selection();
        if (team == null && !managerTeam.getText().isBlank()) {
            showError("Time do técnico", "Selecione um time da lista ou limpe o campo para manter o atual.");
            return;
        }
        String teamId = team == null || Objects.equals(team.id(), manager.teamId()) ? "" : Integer.toString(team.id());
        Boolean humanChange = human.isSelected() == Boolean.TRUE.equals(manager.human()) ? null : human.isSelected();
        try {
            presenter.updateManager(manager.id(), val(managerFields, "Nome"), humanChange, teamId,
                    num(managerFields, "Confianca diretoria"), num(managerFields, "Confianca torcida"), manager.trophies());
        } catch (NumberFormatException e) {
            showError("Dados inválidos", "Informe valores inteiros para a confiança da diretoria e da torcida.");
        }
    }
    private void saveStanding(){LeagueTableRow r=standingTable.selectedRecord();if(r!=null)try{presenter.updateLeagueTableEntry(selectedLeague,r.teamId(),num(standingFields,"Pontos"),num(standingFields,"Vitorias"),num(standingFields,"Empates"),num(standingFields,"Derrotas"),num(standingFields,"Gols pro"),num(standingFields,"Gols contra"));}catch(Exception e){showError("Dados invalidos",e.getMessage());}}
    private void saveCountry(){CountryRow c=countryTable.selectedRecord();if(c!=null)try{presenter.updateCountryLevel(c.id(),Integer.parseInt(countryLevel.getText()));}catch(Exception e){showError("Dados invalidos",e.getMessage());}}
    private void openSave() {
        JFileChooser chooser = createSaveChooser(presenter.getInstallationDirectory());
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION && confirmLeavingChanges("Abrir outro save")) {
            presenter.openSave(chooser.getSelectedFile().toPath());
        }
    }

    static JFileChooser createSaveChooser(Path installationDirectory) {
        JFileChooser chooser = new JFileChooser();
        if (installationDirectory != null) {
            Path saveDirectory = installationDirectory.resolve("sav");
            if (isBrowsableDirectory(saveDirectory)) {
                chooser.setCurrentDirectory(saveDirectory.toFile());
            } else if (isBrowsableDirectory(installationDirectory)) {
                chooser.setCurrentDirectory(installationDirectory.toFile());
            }
        }
        chooser.setDialogTitle("Abrir save do Brasfoot");
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(new FileNameExtensionFilter("Saves do Brasfoot (*.s22)", "s22"));
        return chooser;
    }

    private static boolean isBrowsableDirectory(Path directory) {
        try {
            // Accessing the explicit dot also checks search permission on Unix.
            return Files.isDirectory(directory.resolve(".")) && Files.isReadable(directory);
        } catch (SecurityException e) {
            return false;
        }
    }

    private void chooseSaveMode() {
        if (rulesBusy) return;
        SaveEdit.Preview file = presenter.savePreview();
        if (file == null) return;
        var plans = participantEdits.changes();
        RuleTarget target = ruleTarget();
        if (file.steps().isEmpty() && plans.isEmpty() && target != null && target.editable()) {
            readCareerRules(target, rules -> {
                if (!rules.participants().isEmpty()) {
                    int nextSeason = presenter.currentGameDate().getYear() + 1;
                    boolean saved = rules.participants().values().stream().anyMatch(plan -> plan.year() == nextSeason);
                    if (!saved) {
                        openSaveReview(file, plans, target);
                        return false;
                    }
                    String message = "O plano de participantes já está salvo para " + nextSeason + ".";
                    showStatus(message);
                    if (liveMode) return false;
                    Object[] choices = {"Salvar cópia", "Fechar"};
                    int choice = JOptionPane.showOptionDialog(this, message, "Plano de participantes salvo",
                            JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, choices, choices[1]);
                    if (choice != 0) return false;
                    Path output = presenter.writeSave(true);
                    if (output == null) return false;
                    saveParticipantPlans(target, output, Map.of(), true);
                    return true;
                }
                openSaveReview(file, plans, target);
                return false;
            });
            return;
        }
        openSaveReview(file, plans, target);
    }

    private void openSaveReview(SaveEdit.Preview file, Map<String, SeasonCompetitionPlan> plans, RuleTarget target) {
        boolean editFile = !file.steps().isEmpty();
        boolean participantsOnly = !editFile && !plans.isEmpty();
        var preview = participantEdits.review(file);
        if (liveMode) {
            chooseLiveSaveMode(file, preview, plans, target);
            return;
        }
        Object[] choices = {participantsOnly ? "Salvar plano" : "Substituir arquivo atual", "Salvar cópia", "Cancelar"};
        int choice = JOptionPane.showOptionDialog(this, new SaveReviewPanel(preview, pendingDrafts() > 0, false, participantsOnly),
                "Revisar e salvar", JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, choices, choices[2]);
        if (choice != 0 && choice != 1) return;
        boolean copy = choice == 1;
        Path output = participantsOnly && !copy ? target.save() : presenter.writeSave(copy);
        if (output == null) return;
        if (plans.isEmpty()) showSaveWritten(output);
        else saveParticipantPlans(target, output, plans, copy);
    }

    private void chooseLiveSaveMode(SaveEdit.Preview file, SaveEdit.Preview preview,
                                    Map<String, SeasonCompetitionPlan> plans, RuleTarget target) {
        if (preview.steps().isEmpty()) {
            showStatus("Nenhuma alteração pendente para aplicar.");
            return;
        }
        if (liveOriginalSave == null) {
            showError("Save da carreira indisponível", "Salve a carreira pelo Brasfoot e conecte o editor novamente.");
            return;
        }
        boolean participantsOnly = file.steps().isEmpty();
        List<LivePlayerChange> changes = file.livePlayerChanges().orElse(List.of());
        String saveLabel = participantsOnly ? "Salvar plano" : changes.isEmpty() ? "Recarregar e salvar" : "Aplicar e salvar";
        Object[] choices = {saveLabel, "Cancelar"};
        int choice = JOptionPane.showOptionDialog(this, new SaveReviewPanel(preview, pendingDrafts() > 0, true, participantsOnly),
                "Salvar em " + liveOriginalSave.getFileName(), JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, choices, choices[1]);
        if (choice != 0) return;
        if (participantsOnly) saveParticipantPlans(target, target.save(), plans, false);
        else applyLive(changes, liveOriginalSave, () -> {
            if (!plans.isEmpty()) saveParticipantPlans(target, target.save(), plans, false);
        });
    }

    private void saveParticipantPlans(RuleTarget target, Path output, Map<String, SeasonCompetitionPlan> plans, boolean copy) {
        setRulesBusy(true);
        showStatus("Gravando o plano de participantes…");
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                if (target.live()) {
                    liveGame.writeParticipantPlans(target.connection().jdk(), target.connection().pid(), output, plans);
                } else {
                    if (!Files.isRegularFile(output)) throw new IllegalStateException("O arquivo da carreira não está disponível.");
                    var changes = new Properties();
                    CareerRuleProfile.putParticipantChanges(changes, plans);
                    var profile = CareerRuleProfile.withParticipantChanges(CareerRuleProfile.load(target.save()), changes);
                    CareerRuleProfile.save(output, profile);
                }
                return null;
            }

            @Override protected void done() {
                setRulesBusy(false);
                if (!target.equals(ruleTarget())) return;
                try {
                    get();
                    if (copy) {
                        showStatus("Cópia com plano de participantes salva em " + output);
                    } else {
                        participantEdits.markSaved(plans);
                        showStatus(target.live() ? "Plano de participantes salvo para a próxima temporada."
                                : "Plano salvo. Conecte o Live Editor a esta carreira antes da virada.");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    showError("Falha ao gravar o plano de participantes", copy
                            ? "A cópia foi gravada em " + output + ". " + error.getCause().getMessage()
                            : error.getCause().getMessage());
                }
            }
        }.execute();
    }

    private void applyLive(List<LivePlayerChange> changes, Path original, Runnable afterSave) {
        if (liveConnection == null) return;
        JDialog progress = new JDialog(this, "Aplicando no Brasfoot", Dialog.ModalityType.DOCUMENT_MODAL);
        progress.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        body.add(new JLabel(changes.isEmpty() ? "Recarregando a carreira editada no Brasfoot…"
                : "Aplicando atributos e gravando o save…"), BorderLayout.NORTH);
        JProgressBar indicator = new JProgressBar();
        indicator.setIndeterminate(true);
        body.add(indicator, BorderLayout.CENTER);
        progress.setContentPane(body);
        progress.pack();
        progress.setLocationRelativeTo(this);

        var target = liveConnection;
        String baseline = liveFingerprint;
        new SwingWorker<LiveApplyResult, Void>() {
            @Override protected LiveApplyResult doInBackground() throws Exception {
                byte[] payload = presenter.livePayload();
                String fingerprint = changes.isEmpty()
                        ? liveGame.apply(target.jdk(), target.pid(), baseline, payload)
                        : liveGame.applyPlayerChanges(target.jdk(), target.pid(), baseline, changes);
                try {
                    presenter.saveLiveOriginal(original, payload);
                    return new LiveApplyResult(fingerprint, null);
                } catch (RuntimeException error) {
                    return new LiveApplyResult(fingerprint, error);
                }
            }

            @Override protected void done() {
                progress.dispose();
                try {
                    LiveApplyResult result = get();
                    liveFingerprint = result.fingerprint();
                    if (result.saveError() == null) {
                        presenter.confirmLiveApplied(original);
                        afterSave.run();
                    } else showError("Carreira alterada no jogo, mas não salva", result.saveError().getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    showError("Aplicação interrompida", "Confira o estado da carreira no Brasfoot.");
                } catch (ExecutionException error) {
                    Throwable cause = error.getCause();
                    showError("Falha ao aplicar no Brasfoot", cause.getMessage() == null ? cause.toString() : cause.getMessage());
                }
            }
        }.execute();
        progress.setVisible(true);
    }

    private record LiveApplyResult(String fingerprint, RuntimeException saveError) {}

    private void selectLibrary() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Selecionar biblioteca do Brasfoot");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION
                && confirmLeavingChanges("Trocar biblioteca do Brasfoot")) {
            presenter.selectBrasfootLibrary(chooser.getSelectedFile().toPath());
        }
    }

    private int pendingDrafts() {
        return teamEditor.draftCount() + playerEditor.draftCount() + leagueRulesEditor.draftCount();
    }

    private boolean confirmLeavingChanges(String title) {
        boolean drafts = pendingDrafts() > 0;
        boolean pending = pendingAppliedEdits || !participantEdits.isEmpty();
        if (!drafts && !pending) return true;
        String message = pending
                ? "As alterações não gravadas desta carreira serão descartadas."
                : "Os rascunhos que ainda não foram aplicados serão descartados.";
        return JOptionPane.showConfirmDialog(this, message + "\nDeseja continuar?", title,
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private static void configureColumns(JTable table, int... widths) {
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
    }

    private static JPanel tablePanel(Component filter, RecordTable<?> table, JButton... actions) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        if (filter != null) panel.add(filter, BorderLayout.NORTH);
        panel.add(table.scrollPane(), BorderLayout.CENTER);
        if (actions.length > 0) {
            JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            for (JButton action : actions) footer.add(action);
            panel.add(footer, BorderLayout.SOUTH);
        }
        return panel;
    }

    static JSplitPane editSplit(JComponent table, JComponent editor) {
        table.setMinimumSize(new Dimension(320, 100));
        editor.setMinimumSize(new Dimension(320, 100));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, table, editor);
        split.setContinuousLayout(true);
        split.setResizeWeight(0.62);
        split.setBorder(BorderFactory.createEmptyBorder());
        SwingUtilities.invokeLater(() -> split.setDividerLocation(0.62));
        return split;
    }

    private static Map<String,JTextField> fields(String...names){Map<String,JTextField> m=new LinkedHashMap<>();for(String n:names)m.put(n,new JTextField(12));return m;}
    private static JPanel form(String title,Map<String,JTextField> fields){JPanel p=new JPanel(new GridBagLayout());p.setBorder(BorderFactory.createTitledBorder(title));for(var e:fields.entrySet())addRow(p,e.getKey(),e.getValue());return p;}
    static void addRow(JPanel panel, String label, Component field) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = panel.getComponentCount() / 2;
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(2, 4, 2, 4);
        JLabel caption = new JLabel(label);
        caption.setLabelFor(field instanceof JSpinner spinner
                ? ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField() : field);
        panel.add(caption, constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, constraints);
    }
    private static void addFormFooter(JPanel p,Component c){GridBagConstraints g=new GridBagConstraints();g.gridx=0;g.gridy=(p.getComponentCount()+1)/2;g.gridwidth=2;g.anchor=GridBagConstraints.WEST;g.insets=new Insets(8,4,2,4);p.add(c,g);}
    private static String val(Map<String,JTextField> f,String k){return f.get(k).getText().trim();}
    private static int num(Map<String,JTextField> f,String k){return Integer.parseInt(val(f,k));}
    private static void put(Map<String,JTextField> f,String k,Object v){f.get(k).setText(v==null?"":String.valueOf(v));}
    private static int integer(JSpinner s,int empty){return ((Number)s.getValue()).intValue()==empty?empty:((Number)s.getValue()).intValue();}
    static <T> ListCellRenderer<T> enumRenderer(Function<T,String> label){return (list,value,index,selected,focus)->{JLabel cell=(JLabel)new DefaultListCellRenderer().getListCellRendererComponent(list,value,index,selected,focus);if(value!=null)cell.setText(label.apply(value));return cell;};}
    static String countryName(Integer id){Country country=id==null?null:Country.fromId(id);return country==null?"País desconhecido":country.getName();}
    static DocumentListener change(Runnable r){return new DocumentListener(){public void insertUpdate(DocumentEvent e){r.run();}public void removeUpdate(DocumentEvent e){r.run();}public void changedUpdate(DocumentEvent e){r.run();}};}
    private record CalendarRoundKey(String eventKey, LocalDate date) {}
    private record CalendarCompetitionFilter(String competitionKey,String label) { @Override public String toString(){return label;} }
}
