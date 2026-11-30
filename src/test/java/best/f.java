package best;

import java.util.ArrayList;
import java.util.List;

/** Synthetic career using the documented field layout. */
public final class f {
    private final Club home = new Club(21, "Estrela do Sul", "estrela");
    private final Club away = new Club(64, "Estrela do Sul", "rival");
    private final Club amateur = new Club(85, "Atlético", "atletico");
    private final List<Club> ak = List.of(home);
    private final List<Club> aj = List.of(home, away, amateur);
    private final List<Country> ao;

    public f() {
        Stage stage = new Stage(List.of(away, home));
        Stage other = new Stage(List.of(home));
        away.no.add(new Record(stage, 9, 3, 3, 0, 7, 2));
        home.no.add(new Record(other, 30, 10, 10, 0, 35, 2));
        home.no.add(new Record(stage, 4, 3, 1, 1, 3, 4));
        ao = List.of(new Country(List.of(new Division(null, stage))));
    }

    private static final class Club {
        private final int mU;
        private final String dm;
        private final String mV;
        private final int pais = 29;
        private final int divisao = 1;
        private final int hA = 12;
        private final long nb = 3_000_000_000L;
        private final int nc = 2;
        private final List<Player> nd = List.of(new Player());
        private final List<Record> no = new ArrayList<>();

        private Club(int id, String name, String key) {
            mU = id;
            dm = name;
            mV = key;
        }
    }

    private static final class Player {
        private final String dm = "João Mendes";
        private final int em = 20;
        private final int en = 3;
        private final int er = 1;
        private final int eq = 72;
        private final int eK = 89;
        private final int ey = 4;
        private final int ez = 11;
        private final boolean ek = true;
        private final boolean el = false;
    }

    private record Stage(List<Club> Zb) {
        private static final String nomeLiga = "Primavera";
        private static final String nomeDivisao = "Série A";
    }

    private record Record(Stage nS, int nT, int T, int bX, int d, int nK, int nL) {}
    private record Division(Stage YL, Stage ZU) {}
    private record Country(List<Division> ds) {}
}
