package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import java.awt.Frame;
import java.awt.Window;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class LiveCareerAccess {
    private LiveCareerAccess() {}

    private static final int GZIP_BUFFER_SIZE = 64 * 1024;

    static CapturedCareer capture(Class<?> holder) throws Exception {
        Object current = current(holder);
        ByteArrayOutputStream contents = new ByteArrayOutputStream();
        writeCheckpoint(holder, current, contents);
        return new CapturedCareer(holder, current.getClass(), originalSave(read(current, "bj")), contents);
    }

    static final class CapturedCareer {
        private final Class<?> holder;
        private final Class<?> rootType;
        private final Path save;
        private final ByteArrayOutputStream contents;

        CapturedCareer(Class<?> holder, Class<?> rootType, Path save, ByteArrayOutputStream contents) {
            this.holder = holder;
            this.rootType = rootType;
            this.save = save;
            this.contents = contents;
        }

        Properties writeTo(Path exchange) throws Exception {
            Path destination = exchange.resolve("career.s22");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (OutputStream file = Files.newOutputStream(destination);
                 OutputStream encoded = supportsCompression(holder.getClassLoader()) ? new FastGzip(file) : file) {
                contents.writeTo(new DigestOutputStream(encoded, digest));
            }
            Properties result = new Properties();
            result.setProperty("library", gameLibrary(holder, rootType).toString());
            result.setProperty("fingerprint", fingerprint(digest));
            if (save != null) result.setProperty("save", save.toString());
            return result;
        }
    }

    private static Path originalSave(Object name) {
        if (!(name instanceof String) || ((String) name).trim().isEmpty()) return null;
        try {
            Path saves = Paths.get(System.getProperty("user.dir")).resolve("sav").toAbsolutePath().normalize();
            Path save = saves.resolve(name + ".s22");
            return saves.equals(save.getParent()) && Files.isRegularFile(save) ? save : null;
        } catch (java.nio.file.InvalidPathException invalid) {
            return null;
        }
    }

    static Path currentSave(Class<?> holder) throws Exception {
        return originalSave(read(current(holder), "bj"));
    }

    static Properties apply(Class<?> holder, Path exchange, String expected) throws Exception {
        Object current = current(holder);
        checkedCheckpoint(holder, current, expected);
        ClassLoader loader = holder.getClassLoader();
        Class<?> windows = Class.forName("best.n", false, loader);
        Method load = holder.getDeclaredMethod("c", String.class, boolean.class);
        Method currentMain = windows.getDeclaredMethod("db");
        Method mainWindow = windows.getDeclaredMethod("a", javax.swing.JFrame.class);
        Method currentAux = windows.getDeclaredMethod("dc");
        Method auxWindow = windows.getDeclaredMethod("b", javax.swing.JFrame.class);
        Frame previous = (Frame) currentMain.invoke(null);
        Frame previousAux = (Frame) currentAux.invoke(null);
        if (previous == null || !previous.isShowing() || hasOpenDialog(previous)) {
            throw new IllegalStateException("Deixe o Brasfoot na tela principal da carreira antes de aplicar.");
        }
        Class<?> screen = Class.forName("best.S", false, loader);
        Field screenFrame = field(screen, "cC");
        if (screenFrame.get(null) != previous || Modifier.isFinal(screenFrame.getModifiers())) {
            throw new IllegalStateException("A tela principal desta edição não permite reabrir a carreira ao vivo.");
        }
        Map<Field, Object> previousScreenState = new java.util.LinkedHashMap<>();
        for (Field field : screen.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers)) {
                field.setAccessible(true);
                previousScreenState.put(field, field.get(null));
            }
        }

        byte[] edited = Files.readAllBytes(exchange.resolve("edited.s22"));
        Object[] roots = decode(loader, uncompress(edited));
        if (roots[0] == null || roots[0].getClass() != current.getClass()
                || roots[1] == null || roots[1].getClass() != get(holder, null, "afQ").getClass()) {
            throw new IllegalArgumentException("A cópia editada não corresponde ao formato da carreira aberta.");
        }
        Object name = read(current, "bj");
        Object previousSecondary = get(holder, null, "afQ");
        if (!Objects.equals(name, read(roots[0], "bj"))) {
            set(roots[0], "bj", name);
            ByteArrayOutputStream adjusted = new ByteArrayOutputStream();
            writeSave(loader, roots[0], roots[1], isGzip(edited) ? new FastGzip(adjusted) : adjusted, (byte[]) roots[2]);
            edited = adjusted.toByteArray();
        }
        Path saves = Paths.get(System.getProperty("user.dir")).resolve("sav");
        if (!Files.isDirectory(saves)) throw new IllegalStateException("Pasta sav do Brasfoot não encontrada.");
        // The native loader resolves its argument below sav and uses the career's internal name afterward.
        Path staging = Files.createTempDirectory(saves, ".brasfoot-editor-");
        Path staged = staging.resolve("carreira.s22");
        try {
            Files.write(staged, edited, java.nio.file.StandardOpenOption.CREATE_NEW);
            javax.swing.JFrame fresh = new javax.swing.JFrame(previous.getGraphicsConfiguration());
            try {
                // A null main window tells the loader to restore links and rebuild its screens.
                screenFrame.set(null, fresh);
                mainWindow.invoke(null, new Object[] {null});
                auxWindow.invoke(null, new Object[] {null});
                boolean opened = Boolean.TRUE.equals(load.invoke(null, staging.getFileName() + "/carreira", false));
                Object active = current(holder);
                if (!opened || active == current || !Objects.equals(name, read(active, "bj"))
                        || currentMain.invoke(null) == null) {
                    throw new IllegalStateException("O Brasfoot não confirmou a recarga da carreira editada.");
                }
            } catch (Exception failure) {
                Frame replacement = (Frame) currentMain.invoke(null);
                Frame replacementAux = (Frame) currentAux.invoke(null);
                if (replacement != null && replacement != previous) replacement.dispose();
                if (fresh != replacement) fresh.dispose();
                if (replacementAux != null && replacementAux != previousAux) replacementAux.dispose();
                field(holder, "SR").set(null, current);
                field(holder, "afQ").set(null, previousSecondary);
                for (Map.Entry<Field, Object> old : previousScreenState.entrySet()) old.getKey().set(null, old.getValue());
                mainWindow.invoke(null, previous);
                auxWindow.invoke(null, previousAux);
                previous.setVisible(true);
                throw failure;
            }
            previous.dispose();
            if (previousAux != null && previousAux != previous) previousAux.dispose();
        } finally {
            deleteStaging(staging, staged);
        }

        Properties result = new Properties();
        // Native reinitialization can change the in-memory graph, so fingerprint the active career again.
        result.setProperty("fingerprint", checkpointFingerprint(holder, current(holder)));
        return result;
    }

    private static void deleteStaging(Path staging, Path staged) {
        try {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(staging);
        } catch (java.io.IOException locked) {
            staging.toFile().deleteOnExit();
            staged.toFile().deleteOnExit();
        }
    }

    static Properties applyPlayerChanges(Class<?> holder, Properties request) throws Exception {
        Object career = current(holder);
        String expected = request.getProperty("fingerprint");
        checkedCheckpoint(holder, career, expected);

        Map<Object, Map<Field, ScalarChange>> planned = new IdentityHashMap<>();
        Map<Integer, Object> teams = teamsById(career);
        int count = Integer.parseInt(request.getProperty("count"));
        for (int index = 0; index < count; index++) {
            String prefix = "change." + index + ".";
            Object player = player(teams, request, prefix);
            Field attribute = field(player.getClass(), playerField(request.getProperty(prefix + "attribute")));
            int previous = Integer.parseInt(request.getProperty(prefix + "before"));
            int updated = Integer.parseInt(request.getProperty(prefix + "after"));
            validatePlayerValue(attribute, updated);
            Map<Field, ScalarChange> playerChanges = planned.computeIfAbsent(player, ignored -> new HashMap<>());
            ScalarChange change = playerChanges.get(attribute);
            if (change == null) {
                playerChanges.put(attribute, new ScalarChange(player, attribute, previous, updated));
            } else {
                if (change.after != previous) throw new IllegalArgumentException("Histórico de jogador inconsistente.");
                change.after = updated;
            }
        }

        List<ScalarChange> changes = new ArrayList<>();
        for (Map<Field, ScalarChange> attributes : planned.values()) {
            for (ScalarChange change : attributes.values()) {
                int active = change.field.getInt(change.target);
                if (active == change.after) continue;
                if (active != change.before) {
                    throw new IllegalStateException("Os dados do jogador mudaram. Reconecte antes de aplicar.");
                }
                changes.add(change);
            }
        }

        Properties result = new Properties();
        int applied = 0;
        try {
            for (ScalarChange change : changes) {
                change.field.setInt(change.target, change.after);
                applied++;
            }
            result.setProperty("fingerprint", changes.isEmpty() ? expected : checkpointFingerprint(holder, career));
        } catch (Exception failure) {
            for (int index = applied - 1; index >= 0; index--) {
                ScalarChange change = changes.get(index);
                try {
                    change.field.setInt(change.target, change.before);
                } catch (IllegalAccessException rollback) {
                    failure.addSuppressed(rollback);
                }
            }
            throw failure;
        }
        for (ScalarChange change : changes) {
            if ("eq".equals(change.field.getName())) {
                LiveOverallFreeze.updateIfFrozen(career, change.target, change.after);
            }
        }
        if (!changes.isEmpty()) {
            for (Frame frame : Frame.getFrames()) if (frame.isShowing()) frame.repaint();
        }
        return result;
    }

    static Properties freezeOverall(Class<?> holder, Properties request) throws Exception {
        Object career = current(holder);
        Path save = originalSave(read(career, "bj"));
        if (save == null || !save.equals(Paths.get(request.getProperty("save")))) {
            throw new IllegalStateException("A carreira aberta mudou. Reconecte ao Brasfoot.");
        }
        Object player = player(teamsById(career), request, "");
        Field overall = field(player.getClass(), "eq");
        boolean enabled = Boolean.parseBoolean(request.getProperty("frozen"));
        int value = LiveOverallFreeze.set(field(holder, "SR"), career, player, overall, enabled);
        Properties result = new Properties();
        result.setProperty("overall", Integer.toString(value));
        return result;
    }

    private static Map<Integer, Object> teamsById(Object career) throws Exception {
        Map<Integer, Object> teams = new HashMap<>();
        for (Object team : list(career, "aj")) {
            if (team != null) teams.putIfAbsent((Integer) read(team, "mU"), team);
        }
        for (Object team : list(career, "ak")) {
            if (team != null) teams.putIfAbsent((Integer) read(team, "mU"), team);
        }
        return teams;
    }

    private static Object player(Map<Integer, Object> teams, Properties request, String prefix) throws Exception {
        Object team = teams.get(Integer.parseInt(request.getProperty(prefix + "team")));
        int index = Integer.parseInt(request.getProperty(prefix + "player"));
        if (team != null) {
            List<?> roster = list(team, "nd");
            if (index >= 0 && index < roster.size()) {
                Object player = roster.get(index);
                if (player != null && Objects.equals(read(player, "dm"), request.getProperty(prefix + "name"))) {
                    return player;
                }
            }
        }
        throw new IllegalStateException("O jogador não está mais no elenco capturado. Reconecte ao Brasfoot.");
    }

    private static String playerField(String attribute) {
        switch (attribute) {
            case "OVERALL": return "eq";
            case "ENERGY": return "eK";
            case "GOALKEEPING": return "eA";
            case "SPEED": return "eB";
            case "TECHNIQUE": return "eC";
            case "PASSING": return "eD";
            case "TACKLING": return "eE";
            case "PLAYMAKING": return "eF";
            case "FINISHING": return "eG";
            default: throw new IllegalArgumentException("Atributo de jogador incompatível.");
        }
    }

    private static void validatePlayerValue(Field field, int updated) {
        boolean overall = "eq".equals(field.getName());
        int minimum = overall ? 1 : ("eK".equals(field.getName()) ? -1 : 0);
        int maximum = overall ? Integer.MAX_VALUE : 100;
        if (field.getType() != int.class || updated < minimum || updated > maximum) {
            throw new IllegalArgumentException("Valor de jogador inválido.");
        }
    }

    private static void checkedCheckpoint(Class<?> holder, Object current, String expected) throws Exception {
        if (!checkpointFingerprint(holder, current).equals(expected)) {
            throw new IllegalStateException("A carreira mudou desde a captura. Reconecte antes de aplicar.");
        }
    }

    private static String checkpointFingerprint(Class<?> holder, Object current) throws Exception {
        FingerprintOutput output = new FingerprintOutput();
        writeCheckpoint(holder, current, output);
        return fingerprint(output.digest);
    }

    private static final class ScalarChange {
        final Object target;
        final Field field;
        final int before;
        int after;

        ScalarChange(Object target, Field field, int before, int after) {
            this.target = target;
            this.field = field;
            this.before = before;
            this.after = after;
        }
    }

    private static final class FastGzip extends GZIPOutputStream {
        FastGzip(OutputStream output) throws java.io.IOException {
            super(output, GZIP_BUFFER_SIZE);
            def.setLevel(java.util.zip.Deflater.BEST_SPEED);
        }
    }

    private static final class FingerprintOutput extends OutputStream {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");

        FingerprintOutput() throws java.security.NoSuchAlgorithmException {}

        @Override public void write(int value) {
            digest.update((byte) value);
        }

        @Override public void write(byte[] bytes, int offset, int length) {
            digest.update(bytes, offset, length);
        }
    }

    private static boolean hasOpenDialog(Frame main) {
        for (Window owned : main.getOwnedWindows()) {
            if (owned.isShowing()) return true;
        }
        return false;
    }

    private static Object current(Class<?> holder) throws Exception {
        Object root = get(holder, null, "SR");
        if (root == null || !"best.f".equals(root.getClass().getName())) {
            throw new IllegalStateException("Abra uma carreira no Brasfoot.");
        }
        return root;
    }

    private static void writeCheckpoint(Class<?> holder, Object root, OutputStream output) throws Exception {
        ClassLoader loader = holder.getClassLoader();
        Class<?> preparation = Class.forName("g.b", false, loader);
        Method competitions = preparation.getDeclaredMethod("Ag");
        Method players = preparation.getDeclaredMethod("Ai");
        // The game derives save numbers before serialization. Restore its bookkeeping on the EDT.
        Map<Object, Object[]> originals = new IdentityHashMap<>();
        Map<Class<?>, Map<String, Field>> knownFields = new HashMap<>();
        Map<Class<?>, Method> competitionMethods = new HashMap<>();
        for (Object player : list(root, "ag")) {
            remember(originals, knownFields, player, "ei", "ej");
            for (Object stats : list(player, "eS")) remember(originals, knownFields, stats, "ft");
        }
        for (Object player : list(root, "ah")) remember(originals, knownFields, player, "ei", "ej");
        for (Object transfer : list(root, "au")) remember(originals, knownFields, transfer, "ei", "ej");
        for (Object day : list(root, "as")) {
            Class<?> dayType = day.getClass();
            Method method = competitionMethods.get(dayType);
            if (method == null) {
                method = dayType.getMethod("t");
                competitionMethods.put(dayType, method);
            }
            List<?> entries = (List<?>) method.invoke(day);
            for (Object competition : entries) remember(originals, knownFields, competition, "ei");
        }
        try {
            competitions.invoke(null);
            players.invoke(null);
            writeSave(loader, root, get(holder, null, "afQ"), output, null);
        } finally {
            for (Map.Entry<Object, Object[]> entry : originals.entrySet()) {
                Object[] values = entry.getValue();
                for (int index = 0; index < values.length; index += 2) {
                    ((Field) values[index]).set(entry.getKey(), values[index + 1]);
                }
            }
        }
    }

    private static void remember(Map<Object, Object[]> originals, Map<Class<?>, Map<String, Field>> knownFields,
                                 Object object, String... names) throws Exception {
        if (object == null || originals.containsKey(object)) return;
        Object[] values = new Object[names.length * 2];
        Class<?> type = object.getClass();
        Map<String, Field> fields = knownFields.computeIfAbsent(type, ignored -> new HashMap<>());
        for (int index = 0; index < names.length; index++) {
            String name = names[index];
            Field field = fields.get(name);
            if (field == null) {
                field = field(type, name);
                fields.put(name, field);
            }
            values[index * 2] = field;
            values[index * 2 + 1] = field.get(object);
        }
        originals.put(object, values);
    }

    private static void writeSave(ClassLoader loader, Object root, Object secondary, OutputStream stream,
                                  byte[] extensions) throws Exception {
        Object kryo = newKryo(loader);
        boolean writeNativeExtensions = extensions == null && supportsCompression(loader);
        if (writeNativeExtensions && loader.getResource("components/VarEventLabelsSave.class") != null) {
            Class.forName("components.VarEventLabelsSave", false, loader)
                    .getMethod("install", kryo.getClass()).invoke(null, kryo);
        }
        Class<?> type = Class.forName("com.esotericsoftware.kryo.io.Output", true, loader);
        try (AutoCloseable output = (AutoCloseable) type.getConstructor(OutputStream.class).newInstance(stream)) {
            Method write = kryo.getClass().getMethod("writeClassAndObject", type, Object.class);
            write.invoke(kryo, output, root);
            if (writeNativeExtensions && loader.getResource("components/VacationMode.class") != null) {
                Class.forName("components.VacationMode", false, loader)
                        .getMethod("writeSecondaryAndVacationState", kryo.getClass(), type, Object.class)
                        .invoke(null, kryo, output, secondary);
            } else {
                write.invoke(kryo, output, secondary);
                if (extensions != null) type.getMethod("writeBytes", byte[].class).invoke(output, (Object) extensions);
            }
        }
    }

    private static byte[] uncompress(byte[] payload) throws Exception {
        if (!isGzip(payload)) return payload;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(payload), GZIP_BUFFER_SIZE)) {
            return bytes(gzip);
        }
    }

    private static Object[] decode(ClassLoader loader, byte[] bytes) throws Exception {
        Object kryo = newKryo(loader);
        Class<?> type = Class.forName("com.esotericsoftware.kryo.io.Input", true, loader);
        try (AutoCloseable input = (AutoCloseable) type.getConstructor(byte[].class).newInstance((Object) bytes)) {
            Method read = kryo.getClass().getMethod("readClassAndObject", type);
            Object root = read.invoke(kryo, input);
            Object secondary = read.invoke(kryo, input);
            int position = (Integer) type.getMethod("position").invoke(input);
            return new Object[]{root, secondary, Arrays.copyOfRange(bytes, position, bytes.length)};
        }
    }

    private static Object newKryo(ClassLoader loader) throws Exception {
        Class<?> type = Class.forName("com.esotericsoftware.kryo.Kryo", true, loader);
        Object kryo = type.getDeclaredConstructor().newInstance();
        type.getMethod("setRegistrationRequired", boolean.class).invoke(kryo, false);
        type.getMethod("setClassLoader", ClassLoader.class).invoke(kryo, loader);
        return kryo;
    }

    private static boolean supportsCompression(ClassLoader loader) {
        return loader.getResource("components/SaveCompressionStreams.class") != null;
    }

    private static boolean isGzip(byte[] bytes) {
        return bytes.length > 1 && bytes[0] == 0x1f && (bytes[1] & 0xff) == 0x8b;
    }

    private static String fingerprint(MessageDigest digest) {
        return java.util.Base64.getEncoder().encodeToString(digest.digest());
    }

    private static Path gameLibrary(Class<?> holder, Class<?> root) throws Exception {
        byte[] signature;
        try (java.io.InputStream input = root.getResourceAsStream("/best/f.class")) {
            signature = bytes(input);
        }
        Path directory = Paths.get(System.getProperty("user.dir"));
        List<Path> candidates = new ArrayList<>();
        URL source = holder.getProtectionDomain().getCodeSource() == null ? null
                : holder.getProtectionDomain().getCodeSource().getLocation();
        if (source != null && "file".equals(source.getProtocol())) candidates.add(Paths.get(source.toURI()));
        for (String entry : System.getProperty("java.class.path", "").split(java.io.File.pathSeparator)) {
            candidates.add(directory.resolve(entry));
        }
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile).sorted().forEach(candidates::add);
        }
        for (Path path : candidates) {
            String name = path.getFileName() == null ? "" : path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if ((!name.endsWith(".exe") && !name.endsWith(".jar")) || !Files.isRegularFile(path)) continue;
            try (JarFile jar = new JarFile(path.toFile())) {
                java.util.jar.JarEntry entry = jar.getJarEntry("best/f.class");
                if (entry != null) {
                    try (java.io.InputStream input = jar.getInputStream(entry)) {
                        if (Arrays.equals(signature, bytes(input))) return path.toAbsolutePath().normalize();
                    }
                }
            } catch (java.io.IOException ignored) {
                // Other binaries in the game directory are unrelated.
            }
        }
        throw new IllegalStateException("Não encontrei o executável ou JAR que corresponde à JVM do Brasfoot.");
    }

    private static byte[] bytes(java.io.InputStream input) throws java.io.IOException {
        if (input == null) throw new java.io.IOException("Classe do Brasfoot inacessível.");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    private static List<?> list(Object object, String name) throws Exception {
        Object value = read(object, name);
        return value == null ? java.util.Collections.emptyList() : (List<?>) value;
    }

    private static Object read(Object object, String name) throws Exception {
        return get(object.getClass(), object, name);
    }

    private static void set(Object object, String name, Object value) throws Exception {
        field(object.getClass(), name).set(object, value);
    }

    private static Object get(Class<?> type, Object object, String name) throws Exception {
        return field(type, name).get(object);
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> level = type; level != null; level = level.getSuperclass()) {
            try {
                Field field = level.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Save fields can be declared on a superclass.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }
}
