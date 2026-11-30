package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live;

import br.com.saveeditor.brasfoot.application.ports.out.LiveGamePort;
import br.com.saveeditor.brasfoot.application.shared.LivePlayerChange;
import br.com.saveeditor.brasfoot.domain.CareerRules;
import br.com.saveeditor.brasfoot.domain.PrizeDefault;
import br.com.saveeditor.brasfoot.util.CareerRuleProfile;
import br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan;
import br.com.saveeditor.brasfoot.domain.League;
import br.com.saveeditor.brasfoot.domain.LeagueTableEntry;
import br.com.saveeditor.brasfoot.domain.Player;
import br.com.saveeditor.brasfoot.domain.Team;
import br.com.saveeditor.brasfoot.domain.enums.TeamReputation;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

@Component
public final class JvmLiveGameAdapter implements LiveGamePort {
    private static final String AGENT_PACKAGE = "br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent.";
    private static final String AGENT_ENTRY = AGENT_PACKAGE + "CareerAgentEntry";
    private static final String AGENT = AGENT_PACKAGE + "LiveEditorAgent";
    private static final String CAREER_AGENT = AGENT_PACKAGE + "LiveCareerAccess";
    private static final String RULE_TRANSFORMER = AGENT_PACKAGE + "CareerRuleTransformer";
    private static final String LAUNCHER = AGENT_PACKAGE + "AttachLauncher";
    private static final String ASM_CLASSES = "AnnotationVisitor AnnotationWriter Attribute ByteVector ClassReader "
            + "ClassVisitor ClassWriter Context Edge FieldVisitor FieldWriter Frame Handle Handler Item Label "
            + "MethodVisitor MethodWriter Opcodes Type TypePath TypeReference signature.SignatureReader "
            + "signature.SignatureVisitor signature.SignatureWriter";

    @Override
    public Snapshot read(Path attachJdk, long pid, String club) throws IOException, InterruptedException {
        Properties options = new Properties();
        options.setProperty("club", club == null ? "" : club.strip());
        return exchange(attachJdk, pid, options, null, (fields, directory) -> map(fields));
    }

    @Override
    public Career capture(Path attachJdk, long pid) throws IOException, InterruptedException {
        Properties options = new Properties();
        options.setProperty("operation", "capture");
        return exchange(attachJdk, pid, options, null, (fields, directory) -> new Career(
                Path.of(required(fields, "library")), required(fields, "fingerprint"),
                Files.readAllBytes(directory.resolve("career.s22")),
                Optional.ofNullable(fields.getProperty("save")).map(Path::of),
                Optional.ofNullable(fields.getProperty("rulesWarning"))));
    }

    @Override
    public String applyPlayerChanges(Path attachJdk, long pid, String fingerprint, List<LivePlayerChange> changes)
            throws IOException, InterruptedException {
        Properties options = new Properties();
        options.setProperty("operation", "applyPlayerChanges");
        options.setProperty("fingerprint", fingerprint);
        options.setProperty("count", Integer.toString(changes.size()));
        for (int index = 0; index < changes.size(); index++) {
            LivePlayerChange change = changes.get(index);
            String prefix = "change." + index + ".";
            putTarget(options, prefix, change.target());
            options.setProperty(prefix + "attribute", change.attribute().name());
            options.setProperty(prefix + "before", Integer.toString(change.before()));
            options.setProperty(prefix + "after", Integer.toString(change.after()));
        }
        return exchange(attachJdk, pid, options, null, (fields, directory) -> required(fields, "fingerprint"));
    }

    @Override
    public int setOverallFrozen(Path attachJdk, long pid, Path original, LivePlayerChange.Target target, boolean frozen)
            throws IOException, InterruptedException {
        Properties options = new Properties();
        options.setProperty("operation", "freezeOverall");
        options.setProperty("save", original.toString());
        putTarget(options, "", target);
        options.setProperty("frozen", Boolean.toString(frozen));
        return exchange(attachJdk, pid, options, null, (fields, directory) -> number(fields, "overall"));
    }

    private static void putTarget(Properties options, String prefix, LivePlayerChange.Target target) {
        options.setProperty(prefix + "team", Integer.toString(target.teamId()));
        options.setProperty(prefix + "player", Integer.toString(target.playerIndex()));
        options.setProperty(prefix + "name", target.name());
    }

    @Override
    public String apply(Path attachJdk, long pid, String fingerprint, byte[] edited) throws IOException, InterruptedException {
        Properties options = new Properties();
        options.setProperty("operation", "apply");
        options.setProperty("fingerprint", fingerprint);
        return exchange(attachJdk, pid, options, edited, (fields, directory) -> required(fields, "fingerprint"));
    }

    @Override
    public CareerRules readCareerRules(Path attachJdk, long pid, Path original) throws IOException, InterruptedException {
        Properties options = careerRuleRequest(original, "readCareerRules");
        return exchange(attachJdk, pid, options, null, (fields, directory) -> CareerRules.fromProfile(fields));
    }

    @Override
    public Map<String, PrizeDefault> readDefaultPrizes(Path attachJdk, long pid, Path original, String competitionId)
            throws IOException, InterruptedException {
        Properties options = careerRuleRequest(original, "readDefaultPrizes");
        options.setProperty("competition", competitionId);
        return exchange(attachJdk, pid, options, null, (fields, directory) -> PrizeDefault.fromSchedule(fields));
    }

    @Override
    public void writeCareerRules(Path attachJdk, long pid, Path original, CareerRules rules)
            throws IOException, InterruptedException {
        Properties options = careerRuleRequest(original, "writeCareerRules");
        rules.writeTo(options);
        exchange(attachJdk, pid, options, null, (fields, directory) -> null);
    }

    @Override
    public void writeParticipantPlans(Path attachJdk, long pid, Path original, Map<String, SeasonCompetitionPlan> changes)
            throws IOException, InterruptedException {
        Properties options = careerRuleRequest(original, "writeParticipantPlans");
        CareerRuleProfile.putParticipantChanges(options, changes);
        exchange(attachJdk, pid, options, null, (fields, directory) -> null);
    }

    private static Properties careerRuleRequest(Path original, String operation) {
        Properties options = new Properties();
        options.setProperty("operation", operation);
        options.setProperty("save", original.toString());
        return options;
    }

    private <T> T exchange(Path attachJdk, long pid, Properties options, byte[] edited, Reply<T> reply)
            throws IOException, InterruptedException {
        if (pid <= 0 || pid == ProcessHandle.current().pid()) {
            throw new IllegalArgumentException("Informe o PID do processo do Brasfoot.");
        }
        Path java = attachJdk.resolve("bin").resolve(File.separatorChar == '\\' ? "java.exe" : "java");
        if (!Files.isRegularFile(java)) {
            throw new IOException("JDK de conexão inválido: " + attachJdk);
        }
        Path directory = Files.createTempDirectory("brasfoot-live-");
        Path jar = directory.resolve("agent.jar");
        Path request = directory.resolve("request.properties");
        Path response = directory.resolve("response.properties");
        Path diagnostic = directory.resolve("attach.log");
        try {
            if (edited != null) Files.write(directory.resolve("edited.s22"), edited);
            try (OutputStream output = Files.newOutputStream(request)) {
                options.store(output, null);
            }
            writeAgentJar(jar);
            int seconds = switch (options.getProperty("operation", "read")) {
                case "capture", "applyPlayerChanges", "writeCareerRules", "writeParticipantPlans" -> 45;
                case "apply" -> 95;
                default -> 20;
            };
            runAttach(java, attachJdk.resolve("lib").resolve("tools.jar"), pid, jar, directory, diagnostic, seconds);
            Properties fields = new Properties();
            if (!Files.isRegularFile(response)) throw new IOException("O agente não retornou uma resposta.");
            try (InputStream input = Files.newInputStream(response)) {
                fields.load(input);
            }
            String error = fields.getProperty("error");
            if (error != null) {
                String diagnosticText = fields.getProperty("diagnostic");
                if (diagnosticText != null) {
                    org.slf4j.LoggerFactory.getLogger(JvmLiveGameAdapter.class).debug("Live agent failure {}", diagnosticText);
                }
                throw new IOException(error);
            }
            return reply.read(fields, directory);
        } finally {
            List<Path> files = List.of(request, response, diagnostic, jar, directory.resolve("career.s22"),
                    directory.resolve("edited.s22"));
            files.forEach(JvmLiveGameAdapter::deleteTemporary);
            if (!deleteTemporary(directory)) {
                // The game JVM can retain the agent JAR on Windows until the process exits.
                directory.toFile().deleteOnExit();
                files.stream().filter(Files::exists).forEach(file -> file.toFile().deleteOnExit());
            }
        }
    }

    private static void runAttach(Path java, Path tools, long pid, Path jar, Path directory, Path diagnostic, int seconds)
            throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of(java.toString(), "-Dfile.encoding=UTF-8"));
        String classpath = jar.toString();
        if (Files.isRegularFile(tools)) {
            classpath += File.pathSeparator + tools;
        } else {
            command.addAll(List.of("--add-modules", "jdk.attach"));
        }
        command.addAll(List.of("-cp", classpath, LAUNCHER, Long.toString(pid), jar.toString(), directory.toString()));
        Process launcher = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(diagnostic.toFile())
                .start();
        try {
            if (!launcher.waitFor(seconds, TimeUnit.SECONDS)) {
                throw new IOException("Tempo limite ao conectar à JVM do Brasfoot.");
            }
            if (launcher.exitValue() != 0) {
                throw new IOException("Falha ao conectar ao Brasfoot com o JDK informado: "
                        + new String(Files.readAllBytes(diagnostic), StandardCharsets.UTF_8).strip());
            }
        } finally {
            if (launcher.isAlive()) launcher.destroyForcibly();
        }
    }

    private static void writeAgentJar(Path path) throws IOException {
        Manifest manifest = new Manifest();
        Attributes attributes = manifest.getMainAttributes();
        attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        attributes.putValue("Agent-Class", AGENT_ENTRY);
        attributes.putValue("Can-Retransform-Classes", "true");
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(path), manifest)) {
            List<String> classes = new ArrayList<>(List.of(AGENT_ENTRY, AGENT, CAREER_AGENT, CAREER_AGENT + "$CapturedCareer",
                    CAREER_AGENT + "$ScalarChange", CAREER_AGENT + "$FastGzip", CAREER_AGENT + "$FingerprintOutput",
                    AGENT_PACKAGE + "LiveOverallFreeze", AGENT_PACKAGE + "CareerRuleControl",
                    AGENT_PACKAGE + "SeasonCompetitionHooks", AGENT_PACKAGE + "SeasonCompetitionHooks$Rules",
                    AGENT_PACKAGE + "CareerRuleHooks", AGENT_PACKAGE + "CareerRuleHooks$Rules", RULE_TRANSFORMER,
                    "br.com.saveeditor.brasfoot.util.CompetitionIdentity", "br.com.saveeditor.brasfoot.util.CareerPrizeDefaults",
                    "br.com.saveeditor.brasfoot.util.CareerRuleProfile", "br.com.saveeditor.brasfoot.util.SeasonCompetitionParticipants",
                    "br.com.saveeditor.brasfoot.util.SeasonCompetitionPlan", "br.com.saveeditor.brasfoot.util.SeasonCompetitionFormat", LAUNCHER));
            for (int i = 1; i <= 9; i++) classes.add(RULE_TRANSFORMER + "$" + i);
            for (String type : ASM_CLASSES.split(" ")) classes.add("com.esotericsoftware.asm." + type);
            for (String type : classes) {
                String entry = type.replace('.', '/') + ".class";
                try (InputStream bytes = JvmLiveGameAdapter.class.getResourceAsStream("/" + entry)) {
                    if (bytes == null) throw new IOException("Classe do agente ausente no build: " + type);
                    jar.putNextEntry(new JarEntry(entry));
                    bytes.transferTo(jar);
                    jar.closeEntry();
                }
            }
        }
    }

    private static Snapshot map(Properties fields) throws IOException {
        try {
            Team club = new Team(number(fields, "club.id"), required(fields, "club.name"),
                    Long.parseLong(required(fields, "club.money")),
                    TeamReputation.fromValue(number(fields, "club.reputation")));
            club.setAlias(fields.getProperty("club.key"));
            club.setCountry(number(fields, "club.country"));
            club.setDivision(number(fields, "club.division"));
            club.setLevel(number(fields, "club.level"));

            List<Player> players = new ArrayList<>();
            int count = number(fields, "players");
            for (int index = 0; index < count; index++) {
                String key = "player." + index + ".";
                Player player = new Player(index, required(fields, key + "name"), number(fields, key + "age"),
                        number(fields, key + "strength"), number(fields, key + "position"),
                        number(fields, key + "energy"), 100,
                        Boolean.parseBoolean(required(fields, key + "starLocal")),
                        Boolean.parseBoolean(required(fields, key + "starGlobal")));
                player.setSide(number(fields, key + "side"));
                player.setCharacteristic1(number(fields, key + "trait1"));
                player.setCharacteristic2(number(fields, key + "trait2"));
                players.add(player);
            }

            List<LeagueTableEntry> standings = new ArrayList<>();
            String path = fields.getProperty("league.path");
            if (path == null) return new Snapshot(club, players, Optional.empty(), standings);
            int rows = number(fields, "league.rows");
            String name = String.join(" - ", Stream.of(fields.getProperty("league.name", ""),
                            fields.getProperty("league.division", "")).filter(value -> !value.isBlank()).toList());
            League league = new League(path, name, path, rows);
            for (int index = 0; index < rows; index++) {
                String key = "standing." + index + ".";
                int played = number(fields, key + "played");
                int wins = number(fields, key + "wins");
                int losses = number(fields, key + "losses");
                int scored = number(fields, key + "for");
                int conceded = number(fields, key + "against");
                standings.add(new LeagueTableEntry(index + 1, number(fields, key + "id"),
                        required(fields, key + "name"), number(fields, key + "points"), played, wins,
                        played - wins - losses, losses, scored, conceded, scored - conceded));
            }
            return new Snapshot(club, players, Optional.of(league), standings);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Dados recebidos da JVM inválidos: " + invalid.getMessage(), invalid);
        }
    }

    private static int number(Properties fields, String key) {
        return Integer.parseInt(required(fields, key));
    }

    private static String required(Properties fields, String key) {
        String value = fields.getProperty(key);
        if (value == null) throw new IllegalArgumentException("Campo ausente: " + key);
        return value;
    }

    @FunctionalInterface
    private interface Reply<T> {
        T read(Properties fields, Path directory) throws IOException;
    }

    private static boolean deleteTemporary(Path file) {
        try {
            Files.deleteIfExists(file);
            return true;
        } catch (IOException locked) {
            return false;
        }
    }
}
