package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.application.shared.SaveEdit;
import br.com.saveeditor.brasfoot.domain.CompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

final class ParticipantEdits {
    private final Map<String, Pending> edits = new LinkedHashMap<>();

    boolean isEmpty() { return edits.isEmpty(); }

    void clear() { edits.clear(); }

    SeasonCompetitionPlan current(String key, SeasonCompetitionPlan saved) {
        Pending pending = edits.get(key);
        return pending == null ? saved : pending.plan();
    }

    void stage(CompetitionParticipants competition, SeasonCompetitionPlan saved, SeasonCompetitionPlan updated) {
        String key = competition.profileKey();
        if (updated.equals(saved) || (saved == null && updated.empty())) edits.remove(key);
        else edits.put(key, new Pending(updated, describe(competition, saved, updated)));
    }

    Map<String, SeasonCompetitionPlan> changes() {
        Map<String, SeasonCompetitionPlan> result = new LinkedHashMap<>();
        edits.forEach((key, edit) -> result.put(key, edit.plan()));
        return Map.copyOf(result);
    }

    void markSaved(Map<String, SeasonCompetitionPlan> saved) {
        edits.entrySet().removeIf(entry -> entry.getValue().plan().equals(saved.get(entry.getKey())));
    }

    SaveEdit.Preview review(SaveEdit.Preview file) {
        List<SaveEdit.Step> steps = new ArrayList<>(file.steps());
        for (Pending pending : edits.values()) {
            steps.add(new SaveEdit.Step(pending.review(), false));
        }
        return new SaveEdit.Preview(file.source(), steps);
    }

    private static SaveEdit describe(CompetitionParticipants competition, SeasonCompetitionPlan saved,
                                     SeasonCompetitionPlan plan) {
        List<SaveEdit.Detail> details = new ArrayList<>();
        Map<Integer, Integer> oldSizes = saved == null ? Map.of() : saved.sizes();
        Map<Integer, Integer> oldClubs = saved == null ? Map.of() : saved.clubs();
        var divisions = new TreeSet<>(oldSizes.keySet());
        divisions.addAll(plan.sizes().keySet());
        for (int id : divisions) {
            Integer before = oldSizes.get(id);
            Integer after = plan.sizes().get(id);
            if (Objects.equals(before, after)) continue;
            String label = competition.cup() ? "Vagas" : "Vagas · " + divisionName(competition, id);
            details.add(new SaveEdit.Detail(label, Objects.toString(before, "Padrão do jogo"),
                    Objects.toString(after, "Padrão do jogo")));
        }
        Map<Integer, SeasonCompetitionFormat> oldFormats = saved == null ? Map.of() : saved.formats();
        var formats = new TreeSet<>(oldFormats.keySet());
        formats.addAll(plan.formats().keySet());
        for (int id : formats) {
            var before = oldFormats.get(id);
            var after = plan.formats().get(id);
            if (Objects.equals(before, after)) continue;
            details.add(new SaveEdit.Detail("Fórmula · " + divisionName(competition, id),
                    before == null ? "Fórmula da carreira" : before.description(),
                    after == null ? "Fórmula da carreira" : after.description()));
        }
        var clubs = new TreeSet<>(oldClubs.keySet());
        clubs.addAll(plan.clubs().keySet());
        for (int id : clubs) {
            Integer before = oldClubs.get(id);
            Integer after = plan.clubs().get(id);
            if (Objects.equals(before, after)) continue;
            String club = competition.clubs().stream().filter(entry -> entry.id() == id)
                    .map(CompetitionParticipants.Club::name).findFirst().orElse("Clube " + id);
            details.add(new SaveEdit.Detail(club, assignment(competition, before), assignment(competition, after)));
        }
        return new SaveEdit("Participantes de " + plan.year() + " · " + competition.name(), details);
    }

    private static String assignment(CompetitionParticipants competition, Integer value) {
        if (value == null) return "Padrão do jogo";
        if (competition.cup()) return value == 1 ? "Incluir" : "Excluir";
        return value == 0 ? "Sem divisão" : divisionName(competition, value);
    }

    private static String divisionName(CompetitionParticipants competition, int id) {
        return competition.divisions().stream().filter(division -> division.id() == id)
                .map(CompetitionParticipants.Division::name).findFirst().orElse("Divisão " + id);
    }

    private record Pending(SeasonCompetitionPlan plan, SaveEdit review) {}
}
