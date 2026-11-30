package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import br.com.saveeditor.brasfoot.util.CareerRuleProfile;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionParticipants;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;

import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class CareerRuleControl {
    private static final String HOOKS = "br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent.CareerRuleHooks";
    private static final String PARTICIPANTS = "br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent.SeasonCompetitionHooks";

    private CareerRuleControl() {}

    static void restore(Class<?> holder, Instrumentation instrumentation, Path save) throws Exception {
        if (save == null) return;
        Properties profile = CareerRuleProfile.load(save);
        configure(holder, instrumentation, save, profile);
    }

    static Properties save(Class<?> holder, Instrumentation instrumentation, Properties request) throws Exception {
        Path save = checkedSave(holder, request);
        Properties profile = CareerRuleProfile.validated(request);
        Properties previous = CareerRuleProfile.load(save);
        return applyProfile(holder, instrumentation, save, profile, previous);
    }

    static Properties saveParticipantPlans(Class<?> holder, Instrumentation instrumentation, Properties request) throws Exception {
        Path save = checkedSave(holder, request);
        java.lang.reflect.Field field = holder.getDeclaredField("SR");
        field.setAccessible(true);
        int nextSeason = SeasonCompetitionParticipants.year(field.get(null)) + 1;
        for (String key : request.stringPropertyNames()) {
            if (key.startsWith("participants.") && SeasonCompetitionPlan.parse(request.getProperty(key)).year() != nextSeason) {
                throw new IllegalStateException("A temporada da carreira mudou. Reconecte ao Brasfoot para ajustar o plano.");
            }
        }
        Properties previous = CareerRuleProfile.load(save);
        Properties profile = CareerRuleProfile.withParticipantChanges(previous, request);
        return applyProfile(holder, instrumentation, save, profile, previous);
    }

    private static Properties applyProfile(Class<?> holder, Instrumentation instrumentation, Path save,
                                           Properties profile, Properties previous) throws Exception {
        configure(holder, instrumentation, save, profile);
        try {
            CareerRuleProfile.save(save, profile);
        } catch (Exception error) {
            try {
                configure(holder, instrumentation, save, previous);
            } catch (Exception rollback) {
                error.addSuppressed(rollback);
            }
            throw error;
        }
        return profile;
    }

    static Path checkedSave(Class<?> holder, Properties request) throws Exception {
        Path actual = LiveCareerAccess.currentSave(holder);
        if (actual == null || !actual.equals(Paths.get(request.getProperty("save")))) {
            throw new IllegalStateException("A carreira aberta mudou. Reconecte ao Brasfoot.");
        }
        return actual;
    }

    private static boolean enabled(Properties profile) {
        return Boolean.parseBoolean(profile.getProperty("blockAi")) || profile.stringPropertyNames().stream()
                .anyMatch(key -> key.startsWith("singleFinal.") || key.startsWith("prize."));
    }

    private static void configure(Class<?> holder, Instrumentation instrumentation, Path save, Properties profile)
            throws Exception {
        ClassLoader loader = holder.getClassLoader();
        Class<?> hooks = Class.forName(HOOKS, true, loader);
        if (enabled(profile) && !Boolean.TRUE.equals(hooks.getMethod("installed").invoke(null))) {
            install(loader, instrumentation);
            hooks.getMethod("markInstalled").invoke(null);
        }
        Class<?> participants = Class.forName(PARTICIPANTS, true, loader);
        if (profile.stringPropertyNames().stream().anyMatch(key -> key.startsWith("participants."))
                && !Boolean.TRUE.equals(participants.getMethod("installed").invoke(null))) {
            installParticipants(loader, instrumentation);
            participants.getMethod("markInstalled").invoke(null);
        }
        String filename = save.getFileName().toString();
        String career = filename.substring(0, filename.length() - 4);
        hooks.getMethod("configure", Class.class, String.class, Properties.class)
                .invoke(null, holder, career, profile);
        participants.getMethod("configure", Class.class, String.class, Properties.class)
                .invoke(null, holder, career, profile);
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (type.getClassLoader() == loader && type.getName().equals(
                    "br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent.SeasonParticipantsHooks")) {
                type.getMethod("configure", Class.class, String.class, Properties.class)
                        .invoke(null, holder, career, new Properties());
                break;
            }
        }
    }

    static String participantWarning(Class<?> holder) throws ReflectiveOperationException {
        return (String) Class.forName(PARTICIPANTS, true, holder.getClassLoader()).getMethod("warning").invoke(null);
    }

    private static void installParticipants(ClassLoader loader, Instrumentation instrumentation) throws Exception {
        if (!instrumentation.isRetransformClassesSupported()) {
            throw new IllegalStateException("A JVM selecionada não permite preparar participantes.");
        }
        CareerRuleTransformer transformer = new CareerRuleTransformer(loader);
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(Class.forName("best.Z", false, loader), Class.forName("f.f", false, loader));
        } finally {
            instrumentation.removeTransformer(transformer);
        }
        if (transformer.patches.getOrDefault("best/Z", 0) == 0 || transformer.patches.getOrDefault("f/f", 0) < 2) {
            throw new IllegalStateException("O sorteio de participantes desta edição ainda não é compatível.");
        }
    }

    private static void install(ClassLoader loader, Instrumentation instrumentation) throws Exception {
        if (!instrumentation.isRetransformClassesSupported()) {
            throw new IllegalStateException("A JVM selecionada não permite ativar regras ao vivo.");
        }
        List<Class<?>> targets = new ArrayList<>();
        for (String name : new String[]{"best.F", "best.l", "best.ah", "f.G"}) {
            targets.add(Class.forName(name, false, loader));
        }
        try {
            targets.add(Class.forName("components.AiTransferMarket", false, loader));
        } catch (ClassNotFoundException stockGame) {
            // The original Brasfoot implements these negotiations in best.l and best.F.
        }
        CareerRuleTransformer transformer = new CareerRuleTransformer(loader);
        instrumentation.addTransformer(transformer, true);
        try {
            instrumentation.retransformClasses(targets.toArray(new Class<?>[0]));
        } finally {
            instrumentation.removeTransformer(transformer);
        }
        if (transformer.patches.getOrDefault("best/F", 0) < 2 || transformer.patches.getOrDefault("best/l", 0) < 4
                || transformer.patches.getOrDefault("best/ah", 0) < 1 || transformer.patches.getOrDefault("f/G", 0) < 3
                || (targets.size() > 4 && transformer.patches.getOrDefault("components/AiTransferMarket", 0) < 2)) {
            throw new IllegalStateException("As regras ao vivo não são compatíveis com os métodos desta edição.");
        }
    }
}
