package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live.agent;

import br.com.saveeditor.brasfoot.util.CareerPrizeDefaults;
import br.com.saveeditor.brasfoot.util.CareerRuleProfile;

import java.awt.EventQueue;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static br.com.saveeditor.brasfoot.util.BrasfootConstants.*;

/** Loaded in the game JVM. Uses field reads on the Swing event thread and writes a detached snapshot. */
public final class LiveEditorAgent {
    private LiveEditorAgent() {}

    public static void agentmain(String directory, Instrumentation instrumentation) throws Exception {
        Path exchange = Paths.get(directory);
        Properties request = new Properties();
        try (InputStream input = Files.newInputStream(exchange.resolve("request.properties"))) {
            request.load(input);
        }

        String operation = request.getProperty("operation", "read");
        Properties response;
        try {
            switch (operation) {
                case "capture":
                    Properties captureWarnings = new Properties();
                    LiveCareerAccess.CapturedCareer career = onGameThread(() -> {
                        Class<?> holder = holder(instrumentation.getAllLoadedClasses());
                        try {
                            CareerRuleControl.restore(holder, instrumentation, LiveCareerAccess.currentSave(holder));
                            String warning = CareerRuleControl.participantWarning(holder);
                            if (!warning.isEmpty()) captureWarnings.setProperty("rulesWarning", warning);
                        } catch (Exception | LinkageError error) {
                            captureWarnings.setProperty("rulesWarning", error.toString());
                        }
                        return LiveCareerAccess.capture(holder);
                    }, 35);
                    response = career.writeTo(exchange);
                    response.putAll(captureWarnings);
                    break;
                case "applyPlayerChanges":
                    response = onGameThread(() -> LiveCareerAccess.applyPlayerChanges(
                            holder(instrumentation.getAllLoadedClasses()), request), 35);
                    break;
                case "freezeOverall":
                    response = onGameThread(() -> LiveCareerAccess.freezeOverall(
                            holder(instrumentation.getAllLoadedClasses()), request), 8);
                    break;
                case "readCareerRules":
                    Path activeSave = onGameThread(() -> CareerRuleControl.checkedSave(
                            holder(instrumentation.getAllLoadedClasses()), request), 8);
                    response = CareerRuleProfile.load(activeSave);
                    break;
                case "readDefaultPrizes":
                    response = onGameThread(() -> {
                        Class<?> holder = holder(instrumentation.getAllLoadedClasses());
                        CareerRuleControl.checkedSave(holder, request);
                        return CareerPrizeDefaults.read(field(holder, "SR").get(null), request.getProperty("competition"), true);
                    }, 8);
                    break;
                case "writeCareerRules":
                    response = onGameThread(() -> CareerRuleControl.save(
                            holder(instrumentation.getAllLoadedClasses()), instrumentation, request), 35);
                    break;
                case "writeParticipantPlans":
                    response = onGameThread(() -> CareerRuleControl.saveParticipantPlans(
                            holder(instrumentation.getAllLoadedClasses()), instrumentation, request), 35);
                    break;
                case "apply":
                    response = onGameThread(() -> LiveCareerAccess.apply(
                            holder(instrumentation.getAllLoadedClasses()), exchange, request.getProperty("fingerprint")), 80);
                    break;
                case "read":
                    response = onGameThread(() -> snapshot(instrumentation, request.getProperty("club", "")), 8);
                    break;
                default: throw new IllegalArgumentException("Operação do Live Editor desconhecida.");
            }
        } catch (Exception error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            response = new Properties();
            if (cause instanceof java.lang.reflect.InvocationTargetException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            response.setProperty("error", cause instanceof TimeoutException
                    ? "O Brasfoot não respondeu no prazo. Confira a tela do jogo antes de tentar novamente."
                    : cause.toString());
            if (!(cause instanceof TimeoutException)) {
                java.io.StringWriter trace = new java.io.StringWriter();
                cause.printStackTrace(new java.io.PrintWriter(trace));
                response.setProperty("diagnostic", trace.toString());
            }
        }
        try (OutputStream output = Files.newOutputStream(exchange.resolve("response.properties"),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            response.store(output, null);
        }
    }

    private static <T> T onGameThread(Callable<T> operation, int seconds) throws Exception {
        FutureTask<T> task = new FutureTask<>(operation);
        EventQueue.invokeLater(task);
        try {
            return task.get(seconds, TimeUnit.SECONDS);
        } finally {
            if (!task.isDone()) task.cancel(false);
        }
    }

    private static Properties snapshot(Instrumentation instrumentation, String selector) throws Exception {
        try {
            Object root = career(instrumentation.getAllLoadedClasses());
            Object club = selectClub(root, selector);
            Properties response = new Properties();
            response.setProperty("club.name", (String) read(club, TEAM_NAME));
            putField(response, "club.key", club, TEAM_ALIAS);
            putField(response, "club.id", club, TEAM_ID);
            putField(response, "club.country", club, TEAM_COUNTRY);
            putField(response, "club.division", club, TEAM_DIVISION);
            putField(response, "club.level", club, TEAM_LEVEL);
            putField(response, "club.money", club, TEAM_MONEY);
            putField(response, "club.reputation", club, TEAM_REPUTATION);
            writeRoster(response, list(club, TEAM_PLAYERS));
            writeLeague(response, root, club);
            return response;
        } catch (NoSuchFieldException | ClassCastException error) {
            throw new IllegalStateException("Estrutura do Brasfoot incompatível com o adaptador: " + error.getMessage(), error);
        }
    }

    private static Class<?> holder(Class<?>[] loaded) throws Exception {
        Class<?> holder = null;
        boolean careerClassLoaded = false;
        for (Class<?> type : loaded) {
            if ("c.a".equals(type.getName())) holder = type;
            if ("best.f".equals(type.getName())) careerClassLoaded = true;
        }
        if (holder == null) {
            throw new IllegalStateException("O processo selecionado não contém as classes do Brasfoot. "
                    + "Atualize a lista e selecione o processo do jogo.");
        }
        if (!careerClassLoaded) throw new IllegalStateException("Abra uma carreira no Brasfoot.");
        return holder;
    }

    private static Object career(Class<?>[] loaded) throws Exception {
        Object root = field(holder(loaded), "SR").get(null);
        if (root == null) throw new IllegalStateException("Abra uma carreira no Brasfoot.");
        return root;
    }

    private static Object selectClub(Object root, String selector) throws Exception {
        if (selector.isEmpty()) {
            List<?> managed = list(root, "ak");
            if (managed.size() == 1) return managed.get(0);
            throw new IllegalArgumentException("Informe o nome ou o identificador do clube. Clubes controlados: " + managed.size());
        }
        List<Object> matches = new ArrayList<>();
        for (Object club : list(root, TEAMS_LIST)) {
            if (selector.equalsIgnoreCase((String) read(club, TEAM_ALIAS))) return club;
            if (selector.equalsIgnoreCase((String) read(club, TEAM_NAME))) matches.add(club);
        }
        if (matches.size() == 1) return matches.get(0);
        if (matches.isEmpty()) throw new IllegalArgumentException("Clube não encontrado: " + selector);
        throw new IllegalArgumentException("Há clubes com o nome " + selector + ". Use o identificador do clube.");
    }

    private static void writeRoster(Properties result, List<?> players) throws Exception {
        put(result, "players", players.size());
        for (int index = 0; index < players.size(); index++) {
            Object player = players.get(index);
            String key = "player." + index + ".";
            result.setProperty(key + "name", (String) read(player, PLAYER_NAME));
            putField(result, key + "age", player, PLAYER_AGE);
            putField(result, key + "starLocal", player, PLAYER_STAR_LOCAL);
            putField(result, key + "starGlobal", player, PLAYER_STAR_GLOBAL);
            put(result, key + "position", number(player, PLAYER_POSITION));
            put(result, key + "side", number(player, PLAYER_SIDE));
            put(result, key + "strength", number(player, PLAYER_OVERALL));
            put(result, key + "energy", number(player, PLAYER_ENERGY));
            put(result, key + "trait1", number(player, PLAYER_CHARACTERISTIC_1));
            put(result, key + "trait2", number(player, PLAYER_CHARACTERISTIC_2));
        }
    }

    private static void writeLeague(Properties result, Object root, Object selected) throws Exception {
        // ao -> best.Z.ds -> f.B.YL -> f.s.Zb (already in the game's table order).
        List<?> countries = list(root, "ao");
        for (int countryIndex = 0; countryIndex < countries.size(); countryIndex++) {
            List<?> divisions = list(countries.get(countryIndex), COUNTRY_DIVISIONS);
            for (int divisionIndex = 0; divisionIndex < divisions.size(); divisionIndex++) {
                Object division = divisions.get(divisionIndex);
                for (String leagueField : new String[] {DIVISION_MAIN_LEAGUE, DIVISION_SECONDARY_LEAGUE}) {
                    Object stage = read(division, leagueField);
                    if (stage == null) continue;
                    List<?> clubs = list(stage, "Zb");
                    for (Object club : clubs) {
                        if (club == selected) {
                            result.setProperty("league.path", "root.ao[" + countryIndex + "]."
                                    + COUNTRY_DIVISIONS + "[" + divisionIndex + "]." + leagueField);
                            writeTable(result, stage, clubs);
                            return;
                        }
                    }
                }
            }
        }
    }

    private static void writeTable(Properties result, Object stage, List<?> clubs) throws Exception {
        putField(result, "league.name", stage, "nomeLiga");
        putField(result, "league.division", stage, "nomeDivisao");
        put(result, "league.rows", clubs.size());
        for (int index = 0; index < clubs.size(); index++) {
            Object club = clubs.get(index);
            Object record = null;
            for (Object candidate : list(club, "no")) {
                if (read(candidate, "nS") == stage) {
                    record = candidate;
                    break;
                }
            }
            String key = "standing." + index + ".";
            result.setProperty(key + "name", (String) read(club, TEAM_NAME));
            put(result, key + "id", number(club, TEAM_ID));
            put(result, key + "points", number(record, "nT"));
            put(result, key + "played", number(record, "T"));
            put(result, key + "wins", number(record, "bX"));
            put(result, key + "losses", number(record, "d"));
            put(result, key + "for", number(record, "nK"));
            put(result, key + "against", number(record, "nL"));
        }
    }

    private static List<?> list(Object object, String name) throws Exception {
        Object value = read(object, name);
        return value == null ? Collections.emptyList() : (List<?>) value;
    }

    private static void putField(Properties result, String key, Object object, String field) throws Exception {
        Object value = read(object, field);
        if (value != null) result.setProperty(key, value.toString());
    }

    private static void put(Properties result, String key, int value) {
        result.setProperty(key, Integer.toString(value));
    }

    private static int number(Object object, String name) throws Exception {
        return object == null ? 0 : ((Number) read(object, name)).intValue();
    }

    private static Object read(Object object, String name) throws Exception {
        return field(object.getClass(), name).get(object);
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Some builds inherit shared fields from a base class.
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }
}
