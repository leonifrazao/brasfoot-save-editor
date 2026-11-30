package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.util.StringUtils;

import javax.swing.JTextField;
import java.util.Arrays;
import java.util.function.Predicate;

class SearchField extends JTextField {
    SearchField(String placeholder, int columns) {
        super(columns);
        putClientProperty("JTextField.placeholderText", placeholder);
        putClientProperty("JTextField.showClearButton", true);
        getAccessibleContext().setAccessibleName(placeholder);
    }

    void onSearch(Runnable changed) {
        getDocument().addDocumentListener(SwingMainWindow.change(changed));
    }

    Predicate<String> matcher() {
        String query = StringUtils.normalize(getText()).strip();
        if (query.isEmpty()) return value -> true;
        String[] terms = query.split("\\s+");
        return value -> {
            String normalized = StringUtils.normalize(value);
            return normalized != null && Arrays.stream(terms).allMatch(normalized::contains);
        };
    }
}
