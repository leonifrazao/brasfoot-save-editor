package br.com.saveeditor.brasfoot.infrastructure.adapters.in.swing;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.module.ModuleFinder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class LiveJavaProcesses {
    private static final boolean WINDOWS = File.separatorChar == '\\';
    private static final Path CURRENT_JAVA_HOME = Path.of(System.getProperty("java.home"));
    private static final Set<String> LAUNCHERS = Set.of("java", "javaw", "java.exe", "javaw.exe");
    private static final Pattern BRASFOOT_JAR = Pattern.compile(".*brasfoot.*|realbf[0-9].*|bf[0-9].*");

    private LiveJavaProcesses() {}

    record JavaProcess(long pid, Path executable, String application) {
        @Override
        public String toString() {
            String executableName = executable.getFileName().toString();
            return (application.isEmpty() ? executableName : application + " — " + executableName) + " (PID " + pid + ")";
        }
    }

    static List<JavaProcess> list() {
        long editor = ProcessHandle.current().pid();
        Map<Long, String> windowsApplications = WINDOWS ? windowsApplications() : Map.of();
        try (var processes = ProcessHandle.allProcesses()) {
            return processes.filter(process -> process.pid() != editor)
                    .map(process -> describe(process, windowsApplications))
                    .flatMap(Optional::stream)
                    .filter(process -> !applicationName(process).startsWith("brasfoot-save-editor"))
                    .sorted(Comparator.comparing((JavaProcess process) -> !BRASFOOT_JAR.matcher(applicationName(process)).matches())
                            .thenComparingLong(JavaProcess::pid))
                    .toList();
        }
    }

    private static String applicationName(JavaProcess process) {
        return process.application().toLowerCase(Locale.ROOT);
    }

    private static Optional<JavaProcess> describe(ProcessHandle process, Map<Long, String> windowsApplications) {
        ProcessHandle.Info info = process.info();
        return info.command().map(Path::of)
                .filter(path -> LAUNCHERS.contains(path.getFileName().toString().toLowerCase(Locale.ROOT)))
                .map(path -> new JavaProcess(process.pid(), path,
                        info.arguments().map(LiveJavaProcesses::application).filter(name -> !name.isEmpty())
                                .orElseGet(() -> windowsApplications.getOrDefault(process.pid(), ""))));
    }

    private static Map<Long, String> windowsApplications() {
        // ProcessHandle.Info.arguments() is unavailable on Windows. Ask CIM for the JAR used by each Java process.
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot == null) return Map.of();
        Path powershell = Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
        String script = """
                [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
                Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'" | ForEach-Object {
                    if ($_.CommandLine -match '(?:^|\\s)-jar\\s+(?:"([^"]+)"|([^\\s"]+))') {
                        $jar = $Matches[1] + $Matches[2]
                        "{0} {1}" -f $_.ProcessId, [IO.Path]::GetFileName($jar)
                    }
                }
                """;
        Process lookup = null;
        try {
            String command = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
            lookup = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-EncodedCommand", command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!lookup.waitFor(5, TimeUnit.SECONDS) || lookup.exitValue() != 0) return Map.of();
            Map<Long, String> names = new HashMap<>();
            try (var output = lookup.inputReader(StandardCharsets.UTF_8)) {
                String line;
                while ((line = output.readLine()) != null) {
                    int separator = line.indexOf(' ');
                    if (separator > 0) {
                        names.put(Long.parseLong(line.substring(0, separator)), line.substring(separator + 1));
                    }
                }
            }
            return names;
        } catch (IOException | NumberFormatException ignored) {
            return Map.of();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Map.of();
        } finally {
            if (lookup != null && lookup.isAlive()) lookup.destroyForcibly();
        }
    }

    private static String application(String[] arguments) {
        for (int index = 0; index + 1 < arguments.length; index++) {
            if ("-jar".equals(arguments[index])) return Path.of(arguments[index + 1]).getFileName().toString();
        }
        return "";
    }

    static Optional<Path> findJdk(JavaProcess process) {
        int targetMachine = WINDOWS ? peMachine(process.executable()) : 0;
        if (WINDOWS && targetMachine == 0) return Optional.empty();
        Set<Path> candidates = new LinkedHashSet<>();
        addHomes(candidates, process.executable().getParent());
        candidates.add(CURRENT_JAVA_HOME);
        candidates.add(CURRENT_JAVA_HOME.resolveSibling("attach-jdk-x86"));
        var nearby = candidates.stream()
                .filter(home -> isCompatible(home, targetMachine)).findFirst();
        if (nearby.isPresent()) return nearby;

        candidates.clear();
        String jdkHome = System.getenv("JDK_HOME");
        String javaHome = System.getenv("JAVA_HOME");
        if (jdkHome != null && !jdkHome.isBlank()) candidates.add(Path.of(jdkHome));
        if (javaHome != null && !javaHome.isBlank()) addHomes(candidates, Path.of(javaHome));
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
                if (!entry.isBlank() && entry.indexOf('"') < 0) addHomes(candidates, Path.of(entry));
            }
        }
        if (WINDOWS) {
            for (String variable : List.of("ProgramFiles", "ProgramFiles(x86)", "ProgramW6432")) {
                String programFiles = System.getenv(variable);
                if (programFiles == null) continue;
                for (String vendor : List.of("Java", "Amazon Corretto", "Eclipse Adoptium", "Microsoft", "Zulu", "BellSoft")) {
                    addInstallations(candidates, Path.of(programFiles, vendor));
                }
            }
        } else {
            addInstallations(candidates, Path.of("/usr/lib/jvm"));
        }
        return candidates.stream().filter(home -> isCompatible(home, targetMachine)).findFirst();
    }

    private static void addHomes(Set<Path> candidates, Path location) {
        for (int level = 0; location != null && level < 3; level++, location = location.getParent()) {
            candidates.add(location);
        }
    }

    private static void addInstallations(Set<Path> candidates, Path directory) {
        if (!Files.isDirectory(directory)) return;
        try (Stream<Path> installations = Files.list(directory)) {
            installations.filter(Files::isDirectory).sorted(Comparator.reverseOrder()).forEach(candidates::add);
        } catch (IOException ignored) {
            // An unreadable installation directory does not affect other JDK candidates.
        }
    }

    private static boolean isCompatible(Path home, int targetMachine) {
        Path bin = home.resolve("bin");
        Path java = bin.resolve(WINDOWS ? "java.exe" : "java");
        boolean hasAttach = Files.isRegularFile(home.resolve("lib/tools.jar"))
                || Files.isRegularFile(home.resolve("jmods/jdk.attach.jmod"))
                || Files.isRegularFile(bin.resolve(WINDOWS ? "jcmd.exe" : "jcmd"))
                || (home.equals(CURRENT_JAVA_HOME) && ModuleFinder.ofSystem().find("jdk.attach").isPresent());
        if (!Files.isRegularFile(java) || !hasAttach) return false;
        return !WINDOWS || peMachine(java) == targetMachine;
    }

    private static int peMachine(Path executable) {
        try (var file = new RandomAccessFile(executable.toFile(), "r")) {
            if (file.readUnsignedShort() != 0x4d5a) return 0;
            file.seek(0x3c);
            long header = Integer.toUnsignedLong(Integer.reverseBytes(file.readInt()));
            if (header > file.length() - 6) return 0;
            file.seek(header);
            if (file.readInt() != 0x50450000) return 0;
            return Short.toUnsignedInt(Short.reverseBytes(file.readShort()));
        } catch (IOException ignored) {
            return 0;
        }
    }
}
