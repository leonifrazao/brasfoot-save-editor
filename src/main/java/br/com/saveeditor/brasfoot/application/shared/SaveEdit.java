package br.com.saveeditor.brasfoot.application.shared;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public record SaveEdit(String title, List<Detail> details, List<LivePlayerChange> playerChanges) {
    public SaveEdit {
        details = List.copyOf(details);
        playerChanges = List.copyOf(playerChanges);
    }

    public SaveEdit(String title, List<Detail> details) {
        this(title, details, List.of());
    }

    public record Detail(String field, String before, String after) {}
    public record Step(SaveEdit edit, boolean reversed) {}
    public record Preview(Path source, List<Step> steps) {
        public Optional<List<LivePlayerChange>> livePlayerChanges() {
            List<LivePlayerChange> changes = new ArrayList<>();
            for (Step step : steps) {
                List<LivePlayerChange> edit = step.edit().playerChanges();
                if (edit.isEmpty()) return Optional.empty();
                if (step.reversed()) {
                    for (int i = edit.size() - 1; i >= 0; i--) changes.add(edit.get(i).reversed());
                } else {
                    changes.addAll(edit);
                }
            }
            return changes.isEmpty() ? Optional.empty() : Optional.of(List.copyOf(changes));
        }
    }
    public record HistoryStatus(boolean canUndo, boolean canRedo, boolean pending) {}
}
