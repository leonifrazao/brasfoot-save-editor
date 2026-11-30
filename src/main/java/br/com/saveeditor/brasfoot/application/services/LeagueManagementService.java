package br.com.saveeditor.brasfoot.application.services;

import br.com.saveeditor.brasfoot.application.ports.out.SessionStatePort;
import br.com.saveeditor.brasfoot.application.ports.out.BrasfootGameLibraryPort;
import br.com.saveeditor.brasfoot.domain.League;
import br.com.saveeditor.brasfoot.domain.LeagueRules;
import br.com.saveeditor.brasfoot.domain.LeagueTableEntry;
import br.com.saveeditor.brasfoot.domain.Session;
import br.com.saveeditor.brasfoot.util.BrasfootConstants;
import br.com.saveeditor.brasfoot.util.CompetitionIdentity;
import br.com.saveeditor.brasfoot.util.ReflectionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class LeagueManagementService {

    private static final Logger log = LoggerFactory.getLogger(LeagueManagementService.class);
    private static final int GROUPS_AND_FINAL_FORMAT = 1020;

    private final SessionStatePort sessionStatePort;
    private final SessionResolver sessionResolver;
    private final BrasfootGameLibraryPort gameLibraryPort;

    public LeagueManagementService(SessionStatePort sessionStatePort, SessionResolver sessionResolver,
                                   BrasfootGameLibraryPort gameLibraryPort) {
        this.sessionStatePort = sessionStatePort;
        this.sessionResolver = sessionResolver;
        this.gameLibraryPort = gameLibraryPort;
    }

    public List<League> getLeagues(UUID sessionId) {
        Object root = sessionResolver.loadRequired(sessionId).getContext().getState().getObjetoRaiz();
        List<League> leagues = new ArrayList<>();
        Set<String> seenLeagues = new HashSet<>();

        collectLeagues(root, leagues, seenLeagues, BrasfootConstants.ROOT_PRIMARY_COUNTRIES);
        collectLeagues(root, leagues, seenLeagues, BrasfootConstants.ROOT_SECONDARY_COUNTRIES);

        return leagues;
    }

    public List<LeagueTableEntry> getTable(UUID sessionId, String leagueId) {
        Object root = sessionResolver.loadRequired(sessionId).getContext().getState().getObjetoRaiz();
        Object league = resolveLeague(root, leagueId);
        List<Object> teams = leagueTeams(league);
        List<LeagueTableEntry> table = new ArrayList<>();

        for (int i = 0; i < teams.size(); i++) {
            table.add(toEntry(i + 1, teams.get(i), league));
        }

        return table;
    }

    public LeagueRules getRules(UUID sessionId, String leagueId) {
        Object root = sessionResolver.loadRequired(sessionId).getContext().getState().getObjetoRaiz();
        try {
            return rules(divisionSelection(root, leagueId));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Não foi possível ler o regulamento desta divisão.", error);
        }
    }

    public String prizeCompetitionId(UUID sessionId, String leagueId) {
        Object root = sessionResolver.loadRequired(sessionId).getContext().getState().getObjetoRaiz();
        try {
            return CompetitionIdentity.of(divisionSelection(root, leagueId).division());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Não foi possível identificar a competição desta divisão.", error);
        }
    }

    public LeagueRules updateRules(UUID sessionId, String leagueId, LeagueRules.Update update) {
        Session session = sessionResolver.loadRequired(sessionId);
        try {
            DivisionSelection selection = divisionSelection(session.getContext().getState().getObjetoRaiz(), leagueId);
            LeagueRules current = rules(selection);
            int promoted = Objects.requireNonNullElse(update.promoted(), current.promoted());
            int promotionPlayoff = Objects.requireNonNullElse(update.promotionPlayoffSpots(), current.promotionPlayoffSpots());
            int relegated = Objects.requireNonNullElse(update.relegated(), current.relegated());
            int directlyRelegated = update.directlyRelegated() != null ? update.directlyRelegated()
                    : adjustDirectRelegation(current.relegated(), current.directlyRelegated(), relegated);
            boolean changesPromotion = promoted != current.promoted() || promotionPlayoff != current.promotionPlayoffSpots();
            boolean changesRelegation = relegated != current.relegated() || directlyRelegated != current.directlyRelegated();
            validateMovement(selection, current, promoted, promotionPlayoff, relegated, directlyRelegated,
                    changesPromotion, changesRelegation);

            updateNames(selection, update);
            if (changesPromotion) {
                Object above = selection.above();
                if (promoted != current.promoted()) {
                    int oldDirect = intField(above, BrasfootConstants.DIVISION_DIRECT_RELEGATIONS);
                    ReflectionUtils.setFieldValue(above, BrasfootConstants.DIVISION_RELEGATION_SPOTS, promoted);
                    ReflectionUtils.setFieldValue(above, BrasfootConstants.DIVISION_DIRECT_RELEGATIONS,
                            adjustDirectRelegation(current.promoted(), oldDirect, promoted));
                }
                ReflectionUtils.setFieldValue(selection.division(), BrasfootConstants.DIVISION_PROMOTION_PLAYOFF_SPOTS,
                        promotionPlayoff);
            }
            if (changesRelegation) {
                ReflectionUtils.setFieldValue(selection.division(), BrasfootConstants.DIVISION_RELEGATION_SPOTS, relegated);
                ReflectionUtils.setFieldValue(selection.division(), BrasfootConstants.DIVISION_DIRECT_RELEGATIONS,
                        directlyRelegated);
            }
            sessionStatePort.save(session);
            return rules(selection);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Não foi possível atualizar o regulamento desta divisão.", error);
        }
    }

    private LeagueRules rules(DivisionSelection selection) throws ReflectiveOperationException {
        Object division = selection.division();
        Object above = selection.above();
        Object below = selection.below();
        boolean promotionEditable = selection.ordered() && above != null && !relegationPlayoffDrawn(above);
        Object main = mainStage(division);
        return new LeagueRules(leagueName(main, selection.stage(), BrasfootConstants.LEAGUE_NAME),
                leagueName(main, selection.stage(), BrasfootConstants.LEAGUE_DIVISION_NAME), divisionLabel(above),
                divisionLabel(below), relegated(above), intField(division, BrasfootConstants.DIVISION_PROMOTION_PLAYOFF_SPOTS),
                relegated(division), intField(division, BrasfootConstants.DIVISION_DIRECT_RELEGATIONS),
                promotionEditable, promotionEditable && !seasonFinished(division) && !promotionPlayoffDrawn(division),
                selection.ordered() && !relegationPlayoffDrawn(division));
    }

    private static int adjustDirectRelegation(int previousTotal, int previousDirect, int total) {
        if (total == previousTotal) return previousDirect;
        int playoff = Math.max(0, previousTotal - previousDirect);
        return Math.max(0, total - playoff);
    }

    private void validateMovement(DivisionSelection selection, LeagueRules current, int promoted, int promotionPlayoff,
                                  int relegated, int directlyRelegated, boolean changesPromotion, boolean changesRelegation)
            throws ReflectiveOperationException {
        if (!changesPromotion && !changesRelegation) return;
        if ((changesPromotion && !current.promotionEditable()) || (changesRelegation && !current.relegationEditable())) {
            throw new IllegalArgumentException("O acesso ou rebaixamento já está definido ou indisponível nesta divisão.");
        }
        if (promotionPlayoff != current.promotionPlayoffSpots() && !current.promotionPlayoffEditable()) {
            throw new IllegalArgumentException("As vagas via mata-mata de acesso só podem ser alteradas antes de o jogo definir a fase.");
        }
        if (changesRelegation && (directlyRelegated < 0 || directlyRelegated > relegated)) {
            throw new IllegalArgumentException("O rebaixamento direto deve ficar entre zero e o total de rebaixados.");
        }
        validateTableSlots(selection.division(), promoted, promotionPlayoff, relegated);
        if (changesPromotion && promoted != current.promoted()) {
            validateGroupedPromotionCount(selection.division(), promoted);
            validateDrawnPromotionPlayoff(selection.division(), current.promoted(), promoted, promotionPlayoff);
            Object above = selection.above();
            validateTableSlots(above, relegated(selection.at(selection.index() - 2)),
                    intField(above, BrasfootConstants.DIVISION_PROMOTION_PLAYOFF_SPOTS), promoted);
            int aboveDirect = intField(above, BrasfootConstants.DIVISION_DIRECT_RELEGATIONS);
            validateRelegationPlayoffTiming(above, selection.division(), promoted,
                    adjustDirectRelegation(current.promoted(), aboveDirect, promoted));
        }
        Object below = selection.below();
        if (changesRelegation) validateRelegationPlayoffTiming(selection.division(), below, relegated, directlyRelegated);
        if (changesRelegation && relegated != current.relegated() && below != null) {
            int playoff = intField(below, BrasfootConstants.DIVISION_PROMOTION_PLAYOFF_SPOTS);
            validateGroupedPromotionCount(below, relegated);
            validateDrawnPromotionPlayoff(below, current.relegated(), relegated, playoff);
            validateTableSlots(below, relegated, playoff, relegated(below));
        }
        if (changesRelegation && below == null && relegated > current.relegated()) {
            Object clubs = ReflectionUtils.getFieldValue(selection.country(), BrasfootConstants.COUNTRY_UNATTACHED_CLUBS);
            if (clubs instanceof List<?> pool && relegated > pool.size()) {
                throw new IllegalArgumentException("A última divisão tem apenas " + pool.size() + " clubes disponíveis para repor os rebaixados.");
            }
        }
    }

    private void validateGroupedPromotionCount(Object division, int promoted) throws ReflectiveOperationException {
        Object stage = mainStage(division);
        if (stage == null || intField(stage, BrasfootConstants.LEAGUE_FORMAT_CODE) != GROUPS_AND_FINAL_FORMAT) return;
        Object second = ReflectionUtils.getFieldValue(division, BrasfootConstants.DIVISION_SECONDARY_LEAGUE);
        int qualified = 8;
        int groups = 2;
        if (second != null) {
            int teams = leagueTeams(second).size();
            var groupList = ReflectionUtils.getFieldValue(second, BrasfootConstants.LEAGUE_GROUPS);
            if (teams > 0) qualified = teams;
            if (groupList instanceof List<?> list && !list.isEmpty()) groups = list.size();
        }
        // The game's format adds both finalists first and then all group runners-up as a batch.
        if (promoted == 1 || (promoted > 2 && promoted < 2 + groups) || promoted > qualified) {
            throw new IllegalArgumentException("O formato de " + divisionLabel(division)
                    + " permite zero, duas ou de " + (2 + groups) + " a " + qualified
                    + " vagas de acesso. O Brasfoot promove os finalistas e os vices dos grupos em blocos.");
        }
    }

    private void validateRelegationPlayoffTiming(Object division, Object below, int relegated, int directlyRelegated)
            throws ReflectiveOperationException {
        if (directlyRelegated < relegated && seasonFinished(division) && (below == null || seasonFinished(below))) {
            throw new IllegalArgumentException("A temporada já terminou. As vagas de rebaixamento precisam ser diretas nesta edição.");
        }
    }

    private void validateDrawnPromotionPlayoff(Object division, int previous, int promoted, int playoff)
            throws ReflectiveOperationException {
        if (promotionPlayoffDrawn(division) && (promoted > previous || promoted < playoff)) {
            throw new IllegalArgumentException("O mata-mata de acesso de " + divisionLabel(division)
                    + " já foi definido. Você pode reduzir as vagas diretas e manter as " + playoff + " do mata-mata.");
        }
    }

    private void validateTableSlots(Object division, int promoted, int promotionPlayoff, int relegated)
            throws ReflectiveOperationException {
        if (promotionPlayoff < 0 || promotionPlayoff > Math.min(2, promoted)) {
            throw new IllegalArgumentException(divisionLabel(division) + " permite até duas vagas de acesso por mata-mata, dentro do total de acesso.");
        }
        Object stage = mainStage(division);
        int teams = stage == null ? 0 : leagueTeams(stage).size();
        long top = promotionPlayoff == 0 ? promoted : (long) promoted - promotionPlayoff + 4;
        if (promoted < 0 || relegated < 0 || top + relegated > teams) {
            throw new IllegalArgumentException("As vagas precisam caber na tabela de " + divisionLabel(division) + " ("
                    + teams + " clubes). O mata-mata de acesso envolve quatro clubes.");
        }
    }

    private void updateNames(DivisionSelection selection, LeagueRules.Update update) throws ReflectiveOperationException {
        if (update.name() == null && update.divisionName() == null) return;
        if (update.name() != null && update.name().isBlank()) {
            throw new IllegalArgumentException("Informe o nome da competição.");
        }
        Object division = selection.division();
        for (String field : List.of(BrasfootConstants.DIVISION_MAIN_LEAGUE, BrasfootConstants.DIVISION_SECONDARY_LEAGUE)) {
            Object stage = ReflectionUtils.getFieldValue(division, field);
            if (stage == null || !stage.getClass().getName().equals("f.s")) continue;
            if (update.name() != null) ReflectionUtils.setFieldValue(stage, BrasfootConstants.LEAGUE_NAME, update.name().strip());
            if (update.divisionName() != null) {
                ReflectionUtils.setFieldValue(stage, BrasfootConstants.LEAGUE_DIVISION_NAME, update.divisionName().strip());
            }
        }
    }

    private DivisionSelection divisionSelection(Object root, String leagueId) throws ReflectiveOperationException {
        Object stage = resolveLeague(root, leagueId);
        String divisionPath = leagueId.substring(0, leagueId.lastIndexOf('.'));
        Object division = resolvePath(root, divisionPath);
        Object country = resolvePath(root, divisionPath.substring(0, divisionPath.lastIndexOf('.')));
        List<?> divisions = (List<?>) ReflectionUtils.getFieldValue(country, BrasfootConstants.COUNTRY_DIVISIONS);
        int index = intField(division, BrasfootConstants.DIVISION_NUMBER) - 1;
        return new DivisionSelection(country, divisions, index, division, stage);
    }

    private int relegated(Object division) throws ReflectiveOperationException {
        return division == null ? 0 : intField(division, BrasfootConstants.DIVISION_RELEGATION_SPOTS);
    }

    private Object mainStage(Object division) throws ReflectiveOperationException {
        return ReflectionUtils.getFieldValue(division, BrasfootConstants.DIVISION_MAIN_LEAGUE);
    }

    private String divisionLabel(Object division) throws ReflectiveOperationException {
        if (division == null) return null;
        Object stage = mainStage(division);
        String title = stage == null ? "" : leagueLabel(stage);
        return title.isBlank() ? intField(division, BrasfootConstants.DIVISION_NUMBER) + "ª divisão" : title;
    }

    private boolean seasonFinished(Object division) throws ReflectiveOperationException {
        return Boolean.TRUE.equals(ReflectionUtils.getFieldValue(division, BrasfootConstants.DIVISION_SEASON_FINISHED));
    }

    private boolean promotionPlayoffDrawn(Object division) throws ReflectiveOperationException {
        return ReflectionUtils.getFieldValue(division, BrasfootConstants.DIVISION_PROMOTION_PLAYOFF) != null;
    }

    private boolean relegationPlayoffDrawn(Object division) throws ReflectiveOperationException {
        return ReflectionUtils.getFieldValue(division, BrasfootConstants.DIVISION_RELEGATION_PLAYOFF) != null;
    }

    private record DivisionSelection(Object country, List<?> divisions, int index, Object division, Object stage) {
        Object at(int slot) { return slot >= 0 && slot < divisions.size() ? divisions.get(slot) : null; }
        boolean ordered() { return at(index) == division; }
        Object above() { return ordered() ? at(index - 1) : null; }
        Object below() { return ordered() ? at(index + 1) : null; }
    }

    public LeagueTableEntry updateTableEntry(UUID sessionId, String leagueId, int teamId, int points, int wins,
                                             int draws, int losses, int goalsFor, int goalsAgainst) {
        Session session = sessionResolver.loadRequired(sessionId);
        Object root = session.getContext().getState().getObjetoRaiz();
        Object league = resolveLeague(root, leagueId);
        Object team = findLeagueTeam(league, teamId);
        int played = wins + draws + losses;

        try {
            Object stats = statsObject(team, league);
            if (stats == null) {
                stats = createStats(team, league);
            }
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_POINTS, points);
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_PLAYED, played);
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_WINS, wins);
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_LOSSES, losses);
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_GOALS_FOR, goalsFor);
            ReflectionUtils.setFieldValue(stats, BrasfootConstants.LEAGUE_STATS_GOALS_AGAINST, goalsAgainst);
            sessionStatePort.save(session);
            return toEntry(positionOf(league, teamId), team, league);
        } catch (ReflectiveOperationException e) {
            log.warn("Failed to update league table entry", e);
            throw new IllegalStateException("Could not update league table entry", e);
        }
    }

    private void collectLeagues(Object root, List<League> leagues, Set<String> seenLeagues,
                                String countryListField) {
        Object countriesValue;
        try {
            countriesValue = ReflectionUtils.getFieldValue(root, countryListField);
        } catch (ReflectiveOperationException e) {
            return;
        }

        if (!(countriesValue instanceof List<?> countries)) {
            return;
        }

        for (int countryIndex = 0; countryIndex < countries.size(); countryIndex++) {
            Object country = countries.get(countryIndex);
            Object divisionsValue;
            try {
                divisionsValue = ReflectionUtils.getFieldValue(country, BrasfootConstants.COUNTRY_DIVISIONS);
            } catch (ReflectiveOperationException e) {
                continue;
            }
            if (!(divisionsValue instanceof List<?> divisions)) {
                continue;
            }
            for (int divisionIndex = 0; divisionIndex < divisions.size(); divisionIndex++) {
                Object division = divisions.get(divisionIndex);
                addLeague(leagues, seenLeagues, division,
                        path(countryListField, countryIndex, divisionIndex, BrasfootConstants.DIVISION_MAIN_LEAGUE),
                        BrasfootConstants.DIVISION_MAIN_LEAGUE);
                addLeague(leagues, seenLeagues, division,
                        path(countryListField, countryIndex, divisionIndex, BrasfootConstants.DIVISION_SECONDARY_LEAGUE),
                        BrasfootConstants.DIVISION_SECONDARY_LEAGUE);
            }
        }
    }

    private void addLeague(List<League> leagues, Set<String> seenLeagues, Object division,
                           String path, String leagueField) {
        try {
            Object league = ReflectionUtils.getFieldValue(division, leagueField);
            if (league == null || !league.getClass().getName().equals("f.s")) {
                return;
            }
            List<Object> teams = leagueTeams(league);
            boolean secondPhase = BrasfootConstants.DIVISION_SECONDARY_LEAGUE.equals(leagueField);
            String label = leagueLabel(league, secondPhase ? mainStage(division) : null);
            if (label.isBlank()) label = divisionLabel(division);
            String identity = label.toLowerCase(Locale.ROOT) + "|"
                    + teams.stream().map(this::teamId).sorted().map(String::valueOf)
                    .collect(Collectors.joining(","));
            if (teams.isEmpty()) identity += "|" + System.identityHashCode(league);
            if (!seenLeagues.add(identity)) return;
            if (secondPhase) label += " · 2ª fase";
            leagues.add(new League(path, label, path, teams.size()));
        } catch (ReflectiveOperationException ignored) {
            // Division has no league at this slot.
        }
    }

    private Object resolveLeague(Object root, String leagueId) {
        for (League league : getLeaguesFromRoot(root)) {
            if (league.id().equals(leagueId)) {
                return resolvePath(root, league.path());
            }
        }
        throw new IllegalArgumentException("League not found: " + leagueId);
    }

    private List<League> getLeaguesFromRoot(Object root) {
        List<League> leagues = new ArrayList<>();
        Set<String> seenLeagues = new HashSet<>();
        collectLeagues(root, leagues, seenLeagues, BrasfootConstants.ROOT_PRIMARY_COUNTRIES);
        collectLeagues(root, leagues, seenLeagues, BrasfootConstants.ROOT_SECONDARY_COUNTRIES);
        return leagues;
    }

    private Object resolvePath(Object root, String path) {
        Object current = root;
        String relativePath = path.startsWith("root.") ? path.substring(5) : path;
        for (String token : relativePath.split("\\.")) {
            current = resolveToken(current, token);
        }
        return current;
    }

    private Object resolveToken(Object current, String token) {
        try {
            int bracket = token.indexOf('[');
            if (bracket < 0) {
                return ReflectionUtils.getFieldValue(current, token);
            }
            String fieldName = token.substring(0, bracket);
            int index = Integer.parseInt(token.substring(bracket + 1, token.indexOf(']')));
            Object listValue = ReflectionUtils.getFieldValue(current, fieldName);
            if (listValue instanceof List<?> list) {
                return list.get(index);
            }
            throw new IllegalArgumentException("Path token is not a list: " + token);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Invalid league path token: " + token, e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Object> leagueTeams(Object league) {
        try {
            Object teams = ReflectionUtils.getFieldValue(league, BrasfootConstants.LEAGUE_TEAMS);
            if (teams instanceof List<?> list) {
                return (List<Object>) list;
            }
            return List.of();
        } catch (ReflectiveOperationException e) {
            return List.of();
        }
    }

    private Object findLeagueTeam(Object league, int teamId) {
        return leagueTeams(league).stream()
                .filter(team -> teamId(team) == teamId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Team not found in league: " + teamId));
    }

    private int positionOf(Object league, int teamId) {
        List<Object> teams = leagueTeams(league);
        for (int i = 0; i < teams.size(); i++) {
            if (teamId(teams.get(i)) == teamId) {
                return i + 1;
            }
        }
        return 0;
    }

    private LeagueTableEntry toEntry(int position, Object team, Object league) {
        int[] stats = statsArray(team, league);
        return new LeagueTableEntry(position, teamId(team), teamName(team), stats[0], stats[1], stats[2], stats[3],
                stats[4], stats[5], stats[6], stats[7]);
    }

    private int[] statsArray(Object team, Object league) {
        try {
            Method d = team.getClass().getDeclaredMethod("d", league.getClass());
            d.setAccessible(true);
            Object raw = d.invoke(team, league);
            if (raw != null && raw.getClass().isArray() && Array.getLength(raw) >= 8) {
                int[] out = new int[8];
                for (int i = 0; i < out.length; i++) {
                    out[i] = ((Number) Array.get(raw, i)).intValue();
                }
                return out;
            }
        } catch (ReflectiveOperationException ignored) {
            // Fall back to best.ak fields.
        }

        try {
            Object stats = statsObject(team, league);
            int points = intField(stats, BrasfootConstants.LEAGUE_STATS_POINTS);
            int played = intField(stats, BrasfootConstants.LEAGUE_STATS_PLAYED);
            int wins = intField(stats, BrasfootConstants.LEAGUE_STATS_WINS);
            int losses = intField(stats, BrasfootConstants.LEAGUE_STATS_LOSSES);
            int goalsFor = intField(stats, BrasfootConstants.LEAGUE_STATS_GOALS_FOR);
            int goalsAgainst = intField(stats, BrasfootConstants.LEAGUE_STATS_GOALS_AGAINST);
            int draws = played - wins - losses;
            int goalDifference = goalsFor - goalsAgainst;
            return new int[]{points, played, wins, draws, losses, goalsFor, goalsAgainst, goalDifference};
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read league stats", e);
        }
    }

    private Object statsObject(Object team, Object league) throws ReflectiveOperationException {
        Method c = team.getClass().getDeclaredMethod("c", league.getClass());
        c.setAccessible(true);
        return c.invoke(team, league);
    }

    private Object createStats(Object team, Object league) throws ReflectiveOperationException {
        Class<?> akClass = Class.forName("best.ak", true, gameLibraryPort.getClassLoader());
        Constructor<?> ctor = akClass.getDeclaredConstructor(team.getClass(), league.getClass());
        ctor.setAccessible(true);
        Object stats = ctor.newInstance(team, league);

        Field noField = team.getClass().getDeclaredField("no");
        noField.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<Object> statsList = (List<Object>) noField.get(team);
        statsList.add(stats);

        return stats;
    }

    private int teamId(Object team) {
        return intFieldUnchecked(team, BrasfootConstants.TEAM_ID);
    }

    private String teamName(Object team) {
        try {
            Object value = ReflectionUtils.getFieldValue(team, BrasfootConstants.TEAM_NAME);
            return value == null ? "" : String.valueOf(value);
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    private int intField(Object obj, String fieldName) throws ReflectiveOperationException {
        return ((Number) ReflectionUtils.getFieldValue(obj, fieldName)).intValue();
    }

    private int intFieldUnchecked(Object obj, String fieldName) {
        try {
            return intField(obj, fieldName);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read field: " + fieldName, e);
        }
    }

    private String leagueLabel(Object league) {
        return leagueLabel(league, null);
    }

    private String leagueLabel(Object league, Object fallback) {
        String leagueName = leagueName(league, fallback, BrasfootConstants.LEAGUE_NAME);
        String divisionName = leagueName(league, fallback, BrasfootConstants.LEAGUE_DIVISION_NAME);
        if (leagueName.isBlank() && divisionName.isBlank()) {
            try {
                Object name = league.getClass().getMethod("getNome").invoke(league);
                if (name instanceof String label && !label.isBlank()) return label.strip();
            } catch (ReflectiveOperationException ignored) {
                // Some builds have only the stored stage fields.
            }
        }
        String label = leagueName.isBlank() ? stringField(league, BrasfootConstants.LEAGUE_FALLBACK_NAME) : leagueName;
        if (label.isBlank()) label = divisionName;
        else if (!divisionName.isBlank() && !label.equals(divisionName)) label += " - " + divisionName;
        return label.replaceAll("\\s+", " ").trim();
    }

    private String leagueName(Object main, Object fallback, String field) {
        String preferred = main == null ? "" : stringField(main, field);
        return preferred.isBlank() && fallback != null ? stringField(fallback, field) : preferred;
    }

    private String stringField(Object obj, String fieldName) {
        try {
            Object value = ReflectionUtils.getFieldValue(obj, fieldName);
            return value == null ? "" : String.valueOf(value);
        } catch (ReflectiveOperationException e) {
            return "";
        }
    }

    private String path(String countryListField, int countryIndex, int divisionIndex, String leagueField) {
        return String.format("root.%s[%d].%s[%d].%s", countryListField, countryIndex,
                BrasfootConstants.COUNTRY_DIVISIONS, divisionIndex, leagueField);
    }
}
