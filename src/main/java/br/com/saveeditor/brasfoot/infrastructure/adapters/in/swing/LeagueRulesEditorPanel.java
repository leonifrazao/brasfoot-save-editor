package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.domain.LeagueRules;
import br.com.saveeditor.brasfoot.presentation.presenter.BrasfootPresenter;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

final class LeagueRulesEditorPanel extends RecordEditor<String, LeagueRules> {
    private final BrasfootPresenter presenter;
    private final JTextField name;
    private final JTextField divisionName;
    private final NumericSpinner promoted;
    private final NumericSpinner promotionPlayoff;
    private final NumericSpinner relegated;
    private final NumericSpinner directlyRelegated;
    private final JLabel promotionHint = new JLabel();
    private final JLabel relegationHint = new JLabel();

    LeagueRulesEditorPanel(BrasfootPresenter presenter) {
        super("Selecione uma liga para editar o regulamento.");
        this.presenter = presenter;

        JPanel identity = group("Identificação");
        name = field(identity, "Nome da competição", new JTextField(18));
        divisionName = field(identity, "Nome da divisão", new JTextField(18));

        JPanel promotion = group("Acesso");
        promoted = spots(promotion, "Vagas de acesso", Integer.MAX_VALUE);
        promotionPlayoff = spots(promotion, "Vagas via mata-mata", 2);
        SwingMainWindow.addRow(promotion, "", promotionHint);

        JPanel relegation = group("Rebaixamento");
        relegated = spots(relegation, "Total de rebaixados", Integer.MAX_VALUE);
        directlyRelegated = spots(relegation, "Rebaixados diretos", Integer.MAX_VALUE);
        SwingMainWindow.addRow(relegation, "", relegationHint);
    }

    private NumericSpinner spots(JPanel section, String label, int maximum) {
        return field(section, label, new NumericSpinner(label, 0, 0, maximum));
    }

    @Override String recordName(LeagueRules rules) {
        return rules.name().isBlank() ? "Regulamento da liga" : rules.name();
    }

    @Override void load(LeagueRules rules) {
        enableFields();
        name.setText(rules.name());
        divisionName.setText(rules.divisionName());
        promoted.display(rules.promoted());
        promotionPlayoff.display(rules.promotionPlayoffSpots());
        promoted.setEnabled(rules.promotionEditable());
        promotionPlayoff.setEnabled(rules.promotionPlayoffEditable());
        promotionPlayoff.setToolTipText(rules.promotionEditable() && !rules.promotionPlayoffEditable()
                ? "As vagas via mata-mata já foram definidas nesta temporada." : null);
        relegated.display(rules.relegated());
        directlyRelegated.display(rules.directlyRelegated());
        relegated.setEnabled(rules.relegationEditable());
        directlyRelegated.setEnabled(rules.relegationEditable());
        promotionHint.setText(rules.upperDivision() == null ? "Sem divisão superior"
                : rules.promotionEditable() ? "Vagas vinculadas à divisão de cima" : "Acesso indisponível nesta fase");
        promotionHint.setToolTipText(rules.upperDivision());
        relegationHint.setText(!rules.relegationEditable() ? "Rebaixamento indisponível nesta fase"
                : rules.lowerDivision() == null ? "Reposição por clubes fora das divisões"
                : "Vagas vinculadas à divisão de baixo");
        relegationHint.setToolTipText(rules.lowerDivision());
    }

    @Override boolean save(String id, LeagueRules rules) {
        return presenter.updateLeagueRules(id, new LeagueRules.Update(changedText(name), changedText(divisionName),
                changedNumber(promoted, false), changedNumber(promotionPlayoff, false),
                changedNumber(relegated, false), changedNumber(directlyRelegated, false)));
    }
}
