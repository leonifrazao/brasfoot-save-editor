package br.com.saveeditor.brasfoot.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Properties;

/** Persistent rule overrides shared by the editor and the running game. */
public final class CareerRuleProfile {
    private CareerRuleProfile() {}

    public static Properties load(Path save) throws IOException {
        Properties profile = new Properties();
        Path path = profilePath(save);
        if (Files.isRegularFile(path)) {
            try (InputStream input = Files.newInputStream(path)) {
                profile.load(input);
            }
        }
        return validated(profile);
    }

    public static void save(Path save, Properties profile) throws IOException {
        Properties entries = validated(profile);
        Path path = profilePath(save);
        Files.createDirectories(path.getParent());
        Path pending = Files.createTempFile(path.getParent(), "regulamento-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(pending)) {
                entries.store(output, "Brasfoot Save Editor");
            }
            Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static Path profilePath(Path save) {
        Path file = save.toAbsolutePath().normalize();
        return file.getParent().resolve(".brasfoot-editor").resolve(file.getFileName().toString() + ".properties");
    }

    public static Properties withParticipantChanges(Properties saved, Properties changes) {
        Properties result = new Properties();
        result.putAll(saved);
        for (String key : changes.stringPropertyNames()) {
            if (key.matches("participants\\.(league|cup)\\.[a-zA-Z0-9_.$-]+")) {
                SeasonCompetitionPlan plan = SeasonCompetitionPlan.parse(changes.getProperty(key));
                if (plan.empty()) result.remove(key);
                else result.setProperty(key, plan.encode());
            }
        }
        return validated(result);
    }

    public static void putParticipantChanges(Properties properties, Map<String, SeasonCompetitionPlan> changes) {
        changes.forEach((key, plan) -> properties.setProperty("participants." + key, plan.encode()));
    }

    public static Properties validated(Properties values) {
        Properties result = new Properties();
        result.setProperty("blockAi", Boolean.toString(Boolean.parseBoolean(values.getProperty("blockAi"))));
        for (String key : values.stringPropertyNames()) {
            if (key.startsWith("participants.") && key.matches("participants\\.(league|cup)\\.[a-zA-Z0-9_.$-]+")) {
                SeasonCompetitionPlan plan = SeasonCompetitionPlan.parse(values.getProperty(key));
                if (!plan.empty()) result.setProperty(key, plan.encode());
            }
            if (key.startsWith("singleFinal.") && key.matches("singleFinal\\.[a-zA-Z0-9_.$-]+")
                    && Boolean.parseBoolean(values.getProperty(key))) {
                result.setProperty(key, "true");
            }
            if (!key.startsWith("prize.")) continue;
            if (!key.matches("prize\\.(position|round)\\.[a-zA-Z0-9_.$-]+\\.[1-9][0-9]*")
                    || Integer.parseInt(values.getProperty(key)) < 0) {
                throw new IllegalArgumentException("Premiação inválida no regulamento.");
            }
            result.setProperty(key, values.getProperty(key));
        }
        return result;
    }
}
