package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import br.com.saveeditor.brasfoot.application.ports.out.LiveGamePort;
import br.com.saveeditor.brasfoot.presentation.presenter.BrasfootPresenter;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Selects a running career for the shared editor window. */
final class LiveEditorPanel extends JPanel {
    private final JFrame owner;
    private final LiveGamePort liveGame;
    private final BrasfootPresenter presenter;
    private final Consumer<Capture> openCareer;
    private final JComboBox<LiveJavaProcesses.JavaProcess> processes = new JComboBox<>();
    private final JButton refresh = new JButton("Atualizar lista");
    private final JButton connect = new JButton("Conectar");
    private final JButton cancel = new JButton("Cancelar");
    private final JLabel status = new JLabel(" ");
    private JDialog dialog;
    private boolean busy;

    LiveEditorPanel(JFrame owner, LiveGamePort liveGame, BrasfootPresenter presenter, Consumer<Capture> openCareer) {
        super(new BorderLayout(0, 10));
        this.owner = owner;
        this.liveGame = liveGame;
        this.presenter = presenter;
        this.openCareer = openCareer;
        setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        JLabel label = new JLabel("Processo do Brasfoot");
        label.setLabelFor(processes);
        processes.setPrototypeDisplayValue(new LiveJavaProcesses.JavaProcess(99999, Path.of("javaw.exe"), "Brasfoot"));
        JPanel selection = new JPanel(new BorderLayout(8, 0));
        selection.add(processes, BorderLayout.CENTER);
        selection.add(refresh, BorderLayout.EAST);
        JPanel form = new JPanel(new BorderLayout(0, 5));
        form.add(label, BorderLayout.NORTH);
        form.add(selection, BorderLayout.CENTER);
        form.add(status, BorderLayout.SOUTH);
        add(form, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        cancel.addActionListener(event -> dialog.setVisible(false));
        actions.add(cancel);
        actions.add(connect);
        add(actions, BorderLayout.SOUTH);

        connect.setEnabled(false);
        connect.addActionListener(event -> connect());
        refresh.addActionListener(event -> refresh());
        processes.addActionListener(event -> {
            var process = selected();
            processes.setToolTipText(process == null ? null : process.executable().toString());
            connect.setEnabled(!busy && process != null);
        });
    }

    void open() {
        if (dialog == null) {
            dialog = new JDialog(owner, "Conectar ao Brasfoot", java.awt.Dialog.ModalityType.DOCUMENT_MODAL);
            dialog.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
            dialog.setContentPane(this);
            dialog.getRootPane().setDefaultButton(connect);
            dialog.pack();
            dialog.setLocationRelativeTo(owner);
        }
        if (!busy) refresh();
        dialog.setVisible(true);
    }

    private void refresh() {
        var previous = selected();
        setBusy(true, "Procurando processos Java…");
        new SwingWorker<List<LiveJavaProcesses.JavaProcess>, Void>() {
            @Override protected List<LiveJavaProcesses.JavaProcess> doInBackground() {
                return LiveJavaProcesses.list();
            }

            @Override protected void done() {
                try {
                    var running = get();
                    processes.setModel(new DefaultComboBoxModel<>(running.toArray(LiveJavaProcesses.JavaProcess[]::new)));
                    if (previous != null && running.contains(previous)) processes.setSelectedItem(previous);
                    setBusy(false, running.isEmpty() ? "Abra uma carreira no Brasfoot e atualize a lista." : " ");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    setBusy(false, "Busca interrompida.");
                } catch (ExecutionException error) {
                    showError(error.getCause());
                }
            }
        }.execute();
    }

    private void connect() {
        var process = selected();
        if (process == null || busy) return;
        setBusy(true, "Capturando a carreira…");
        cancel.setEnabled(false);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        new SwingWorker<Capture, String>() {
            @Override protected Capture doInBackground() throws IOException, InterruptedException {
                Path jdk = LiveJavaProcesses.findJdk(process).orElseThrow(() -> new IOException(
                        "JDK compatível não encontrado. No Windows, extraia o ZIP completo do editor."));
                var career = liveGame.capture(jdk, process.pid());
                publish("Carregando dados da carreira…");
                Path source = career.originalSave().orElseGet(() -> career.library().resolveSibling("carreira-ao-vivo.s22"));
                var prepared = presenter.prepareLiveCareer(career.library(), career.payload(), source);
                return new Capture(new Connection(jdk, process.pid()), career.fingerprint(),
                        career.originalSave().orElse(null), prepared, career.rulesWarning().orElse(null));
            }

            @Override protected void process(List<String> messages) {
                status.setText(messages.get(messages.size() - 1));
            }

            @Override protected void done() {
                try {
                    Capture result = get();
                    setBusy(false, " ");
                    openCareer.accept(result);
                    dialog.setVisible(false);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    setBusy(false, "Captura interrompida.");
                } catch (ExecutionException error) {
                    showError(error.getCause());
                } finally {
                    cancel.setEnabled(true);
                    dialog.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
                }
            }
        }.execute();
    }

    private LiveJavaProcesses.JavaProcess selected() {
        return (LiveJavaProcesses.JavaProcess) processes.getSelectedItem();
    }

    private void setBusy(boolean value, String message) {
        busy = value;
        status.setText(message);
        refresh.setEnabled(!value);
        processes.setEnabled(!value);
        connect.setEnabled(!value && selected() != null);
    }

    private void showError(Throwable error) {
        setBusy(false, "A conexão falhou.");
        if (dialog.isVisible()) {
            JOptionPane.showMessageDialog(dialog, error.getMessage(), "Falha ao conectar", JOptionPane.ERROR_MESSAGE);
        }
    }

    record Connection(Path jdk, long pid) {}
    record Capture(Connection connection, String fingerprint, Path originalSave,
                   BrasfootPresenter.PreparedLiveCareer prepared, String rulesWarning) {}
}
