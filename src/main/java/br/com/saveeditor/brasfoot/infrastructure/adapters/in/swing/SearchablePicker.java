package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import javax.swing.*;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Vector;
import java.util.function.Consumer;
import java.util.function.Function;

class SearchablePicker<T> extends SearchField {
    private final Function<T, ?> key;
    private final Function<T, String> label;
    private final Function<T, String> searchText;
    private final JList<T> suggestions = new JList<>();
    private List<T> matches = List.of();
    private final JScrollPane scroll = new JScrollPane(suggestions);
    private final JPopupMenu popup = new JPopupMenu();
    private List<T> items = List.of();
    private Consumer<T> listener = item -> {};
    private T selection;
    private boolean settingText;

    SearchablePicker(String placeholder, Function<T, ?> key, Function<T, String> label, Function<T, String> searchText) {
        super(placeholder, 24);
        this.key = key;
        this.label = label;
        this.searchText = searchText;
        setEnabled(false);
        getAccessibleContext().setAccessibleDescription("Use as setas para navegar e Enter para selecionar.");
        suggestions.setCellRenderer(SwingMainWindow.enumRenderer(label));
        suggestions.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestions.setFixedCellHeight(getPreferredSize().height);
        suggestions.setFocusable(false);
        suggestions.getAccessibleContext().setAccessibleName("Resultados de " + placeholder);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setFocusable(false);
        popup.setFocusable(false);
        popup.add(scroll);

        onSearch(this::textChanged);
        bind(KeyEvent.VK_DOWN, "nextSuggestion", () -> navigate(1));
        bind(KeyEvent.VK_UP, "previousSuggestion", () -> navigate(-1));
        bind(KeyEvent.VK_ENTER, "chooseSuggestion", this::commitSuggestion);
        bind(KeyEvent.VK_ESCAPE, "closeSuggestions", () -> popup.setVisible(false));
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {
                if (selection != null) selectAll();
            }

            @Override public void focusLost(FocusEvent event) {
                popup.setVisible(false);
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && selection == null) showSuggestions();
            }
        });
        suggestions.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                int row = suggestions.locationToIndex(event.getPoint());
                if (SwingUtilities.isLeftMouseButton(event) && row >= 0
                        && suggestions.getCellBounds(row, row).contains(event.getPoint())) {
                    suggestions.setSelectedIndex(row);
                    commitSuggestion();
                }
            }
        });
    }

    void onSelection(Consumer<T> listener) {
        this.listener = listener;
    }

    T selection() {
        return selection;
    }

    void setItems(List<T> values) {
        items = values.stream().sorted(Comparator.comparing(label, String.CASE_INSENSITIVE_ORDER)).toList();
        setEnabled(!items.isEmpty());
        if (selection == null && !items.isEmpty()) {
            updateSuggestions();
        } else {
            setSelection(selection == null ? null : find(key.apply(selection)));
        }
    }

    void selectByKey(Object id) {
        setSelection(find(id));
    }

    void setSelection(T item) {
        selection = item;
        settingText = true;
        try {
            setText(item == null ? "" : label.apply(item));
        } finally {
            settingText = false;
        }
        popup.setVisible(false);
        updateSuggestions();
    }

    private T find(Object id) {
        return items.stream().filter(item -> Objects.equals(key.apply(item), id)).findFirst().orElse(null);
    }

    private void textChanged() {
        if (settingText) return;
        boolean wasSelected = selection != null;
        selection = null;
        updateSuggestions();
        if (wasSelected) listener.accept(null);
        if (hasFocus()) showSuggestions();
    }

    private void updateSuggestions() {
        var query = matcher();
        matches = selection != null ? items
                : items.stream().filter(item -> query.test(label.apply(item) + " " + searchText.apply(item))).toList();
        suggestions.setListData(new Vector<>(matches));
        if (!matches.isEmpty()) suggestions.setSelectedIndex(0);
        boolean noMatches = matches.isEmpty() && !getText().isBlank();
        putClientProperty("JComponent.outline", noMatches ? "error" : null);
        if (matches.isEmpty()) popup.setVisible(false);
        else if (popup.isVisible()) sizePopup();
    }

    private void navigate(int direction) {
        if (matches.isEmpty()) return;
        if (!popup.isVisible()) {
            showSuggestions();
            return;
        }
        int row = Math.max(0, Math.min(matches.size() - 1, suggestions.getSelectedIndex() + direction));
        suggestions.setSelectedIndex(row);
        suggestions.ensureIndexIsVisible(row);
    }

    private void commitSuggestion() {
        T item = suggestions.getSelectedValue();
        if (item == null || (selection != null && !popup.isVisible())) return;
        setSelection(item);
        listener.accept(item);
    }

    private void showSuggestions() {
        if (!isShowing() || !isEnabled() || matches.isEmpty()) return;
        if (!popup.isVisible()) {
            sizePopup();
            popup.show(this, 0, getHeight());
        }
    }

    private void sizePopup() {
        Dimension size = new Dimension(Math.max(getWidth(), 200),
                Math.min(matches.size(), 9) * suggestions.getFixedCellHeight() + 4);
        scroll.setPreferredSize(size);
        popup.pack();
    }

    private void bind(int keyCode, String name, Runnable action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyCode, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { action.run(); }
        });
    }
}
