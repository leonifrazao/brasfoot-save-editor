package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.domain.CareerRuleCompetition;
import br.com.saveeditor.brasfoot.domain.CareerRules;
import br.com.saveeditor.brasfoot.domain.PrizeDefault;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;

final class CompetitionPrizesPanel extends JPanel {
    @FunctionalInterface
    interface PrizeLoader {
        Map<String, PrizeDefault> load(String competition) throws Exception;
    }

    private final SearchablePicker<CareerRuleCompetition> competitions = new SearchablePicker<>(
            "Pesquisar competição…", CareerRuleCompetition::id, CareerRuleCompetition::name, competition -> "");
    private final JComboBox<Event> events = new JComboBox<>();
    private final JCheckBox singleFinal = new JCheckBox("Final em jogo único");
    private final NumericSpinner amount = new NumericSpinner("Premiação", 0, 0, Integer.MAX_VALUE);
    private final JButton setPrize = new JButton("Definir prêmio");
    private final JButton resetPrize = new JButton("Usar padrão do jogo");
    private final JLabel defaultPrize = new JLabel(" ");
    private final JLabel currentPrize = new JLabel(" ");
    private final JLabel formError = new JLabel(" ");
    private final NumberFormat format = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"));
    private final CareerRules existing;
    private final Map<String, Integer> prizes;
    private final Set<String> singleFinals;
    private final PrizeLoader loader;
    private final Map<String, Map<String, PrizeDefault>> defaults = new HashMap<>();
    private final boolean editable;
    private boolean refreshing;
    private String pendingDefaults;
    private SwingWorker<Map<String, PrizeDefault>, Void> worker;

    CompetitionPrizesPanel(List<CareerRuleCompetition> choices, CareerRules existing, boolean editable,
                          String hint, PrizeLoader loader) {
        super(new BorderLayout(0, 12));
        this.existing = existing;
        this.editable = editable;
        this.loader = loader;
        prizes = new HashMap<>(existing.prizes());
        singleFinals = new HashSet<>(existing.singleFinals());

        JPanel form = new JPanel(new GridBagLayout());
        if (choices.size() == 1) {
            SwingMainWindow.addRow(form, "Competição", new JLabel(choices.get(0).name()));
        } else {
            SwingMainWindow.addRow(form, "Competição", competitions);
        }
        if (choices.stream().anyMatch(CareerRuleCompetition::nationalCup)) {
            SwingMainWindow.addRow(form, "Formato", singleFinal);
            singleFinal.setToolTipText("Vale para finais que o Brasfoot ainda vai sortear.");
        }
        SwingMainWindow.addRow(form, choices.stream().allMatch(CareerRuleCompetition::cup) ? "Fase" : "Posição ou fase", events);
        SwingMainWindow.addRow(form, "Valor padrão", defaultPrize);
        SwingMainWindow.addRow(form, "Valor atual", currentPrize);
        if (editable) {
            SwingMainWindow.addRow(form, "Novo valor", amount);
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 0));
            buttons.add(setPrize);
            buttons.add(resetPrize);
            SwingMainWindow.addRow(form, "", buttons);
            SwingMainWindow.addRow(form, "", formError);
        }
        add(form, BorderLayout.CENTER);
        if (hint != null) add(new JLabel(hint), BorderLayout.SOUTH);

        singleFinal.addActionListener(event -> {
            var selected = competitions.selection();
            if (selected == null) return;
            if (singleFinal.isSelected()) singleFinals.add(selected.id());
            else singleFinals.remove(selected.id());
        });
        competitions.setItems(choices);
        if (!choices.isEmpty()) competitions.setSelection(choices.get(0));
        competitions.onSelection(competition -> selectCompetition());
        events.addActionListener(event -> { if (!refreshing) selectEvent(); });
        setPrize.addActionListener(event -> {
            try {
                prizes.put(prizeKey(), amount.readInt(false));
                selectEvent();
            } catch (IllegalArgumentException error) {
                formError.setText(error.getMessage());
            }
        });
        resetPrize.addActionListener(event -> {
            prizes.remove(prizeKey());
            selectEvent();
        });
        selectCompetition();
    }

    CareerRules rules() {
        String key = prizeKey();
        if (editable && key != null && !amount.input().getText().isBlank()) prizes.put(key, amount.readInt(false));
        return new CareerRules(existing.blockAiTransfers(), singleFinals, prizes, existing.participants());
    }

    @Override public void removeNotify() {
        if (worker != null) worker.cancel(true);
        super.removeNotify();
    }

    private void selectCompetition() {
        var selected = competitions.selection();
        if (worker != null) worker.cancel(true);
        pendingDefaults = null;
        singleFinal.setEnabled(editable && selected != null && selected.nationalCup());
        singleFinal.setSelected(selected != null && singleFinals.contains(selected.id()));
        rebuildEvents(null);
        if (selected != null && !defaults.containsKey(selected.id())) readDefaults(selected.id());
        selectEvent();
    }

    private void rebuildEvents(Event previous) {
        var selected = competitions.selection();
        List<Event> options = new ArrayList<>();
        if (selected != null) {
            if (selected.tablePrize()) {
                int positions = selected.positions() > 0 ? selected.positions() : 100;
                for (int place = 1; place <= positions; place++) options.add(new Event("position", place, place + "º lugar"));
            }
            if (selected.kind() != 1) {
                var sizes = new TreeSet<>(List.of(2, 4, 8, 16, 20, 24, 32, 40, 48, 64, 80, 96, 128, 256));
                defaults.getOrDefault(selected.id(), Map.of()).keySet().stream()
                        .filter(key -> key.startsWith("round."))
                        .map(key -> Integer.parseInt(key.substring("round.".length())))
                        .forEach(sizes::add);
                for (int clubs : sizes) options.add(new Event("round", clubs, roundLabel(clubs)));
            }
        }
        refreshing = true;
        try {
            events.setModel(new DefaultComboBoxModel<>(options.toArray(Event[]::new)));
            if (options.contains(previous)) events.setSelectedItem(previous);
            events.setEnabled(!options.isEmpty());
        } finally {
            refreshing = false;
        }
    }

    private static String roundLabel(int clubs) {
        return switch (clubs) {
            case 2 -> "Final";
            case 4 -> "Semifinal";
            case 8 -> "Quartas de final";
            case 16 -> "Oitavas de final";
            default -> "Fase de " + clubs + " clubes";
        };
    }

    private void readDefaults(String id) {
        pendingDefaults = id;
        worker = new SwingWorker<>() {
            @Override protected Map<String, PrizeDefault> doInBackground() throws Exception { return loader.load(id); }

            @Override protected void done() {
                if (isCancelled() || competitions.selection() == null || !id.equals(competitions.selection().id())) return;
                pendingDefaults = null;
                try {
                    defaults.put(id, get());
                    rebuildEvents((Event) events.getSelectedItem());
                    showValues();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException failure) {
                    defaultPrize.setText("Não foi possível consultar");
                    defaultPrize.setToolTipText(failure.getCause().getMessage());
                    currentPrize.setText(prizes.containsKey(prizeKey())
                            ? format.format(prizes.get(prizeKey())) + " (personalizado)" : "Padrão do jogo");
                }
            }
        };
        worker.execute();
    }

    private void selectEvent() {
        String key = prizeKey();
        amount.setEnabled(editable && key != null);
        amount.display(key == null ? null : prizes.get(key));
        setPrize.setEnabled(editable && key != null);
        resetPrize.setEnabled(editable && key != null && prizes.containsKey(key));
        formError.setText(" ");
        showValues();
    }

    private void showValues() {
        var selected = competitions.selection();
        Event event = (Event) events.getSelectedItem();
        String key = prizeKey();
        defaultPrize.setToolTipText(null);
        if (selected == null || event == null) {
            defaultPrize.setText(" ");
            currentPrize.setText(" ");
            return;
        }
        PrizeDefault standard = defaults.getOrDefault(selected.id(), Map.of()).get(event.key());
        String shown = standard == null ? (selected.id().equals(pendingDefaults) ? "Consultando…" : "Valor indisponível")
                : standard.minimum() == standard.maximum() ? format.format(standard.minimum())
                : format.format(standard.minimum()) + " a " + format.format(standard.maximum());
        defaultPrize.setText(shown);
        Integer custom = prizes.get(key);
        currentPrize.setText(custom != null ? format.format(custom) + " (personalizado)"
                : standard == null ? "Padrão do jogo" : shown + " (padrão)");
    }

    private String prizeKey() {
        var selected = competitions.selection();
        Event event = (Event) events.getSelectedItem();
        return selected == null || event == null ? null : event.type() + "." + selected.id() + "." + event.number();
    }

    private record Event(String type, int number, String label) {
        String key() { return type + "." + number; }
        @Override public String toString() { return label; }
    }
}
