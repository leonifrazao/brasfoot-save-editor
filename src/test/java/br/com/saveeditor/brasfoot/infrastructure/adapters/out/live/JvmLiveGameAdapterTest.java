package br.com.saveeditor.brasfoot.infrastructure.adapters.out.live;

import br.com.saveeditor.brasfoot.domain.LeagueTableEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JvmLiveGameAdapterTest {
    private static final Path JDK = Path.of(System.getProperty("java.home"));

    @Test
    void readsAnOpenCareerIntoExistingDomainObjects(@TempDir Path temporary) throws Exception {
        Path java = JDK.resolve("bin").resolve(File.separatorChar == '\\' ? "java.exe" : "java");
        String classpath = Path.of(c.a.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        Path ready = temporary.resolve("ready");
        Process game = new ProcessBuilder(java.toString(), "-cp", classpath, "c.a", ready.toString())
                .redirectErrorStream(true)
                .redirectOutput(temporary.resolve("game.log").toFile())
                .start();
        try {
            awaitFixture(game, ready);
            var adapter = new JvmLiveGameAdapter();
            var snapshot = adapter.read(JDK, game.pid(), null);

            assertThat(snapshot.club().getAlias()).isEqualTo("estrela");
            assertThat(snapshot.club().getMoney()).isEqualTo(3_000_000_000L);
            assertThat(snapshot.players()).singleElement().satisfies(player -> {
                assertThat(player.getName()).isEqualTo("João Mendes");
                assertThat(player.getAge()).isEqualTo(20);
                assertThat(player.getOverall()).isEqualTo(72);
                assertThat(player.getEnergy()).isEqualTo(89);
                assertThat(player.getPosition()).isEqualTo(3);
                assertThat(player.getSide()).isEqualTo(1);
                assertThat(player.getCharacteristic1()).isEqualTo(4);
                assertThat(player.getCharacteristic2()).isEqualTo(11);
                assertThat(player.isStarLocal()).isTrue();
            });
            assertThat(snapshot.league()).hasValueSatisfying(league -> {
                assertThat(league.name()).isEqualTo("Primavera - Série A");
                assertThat(league.path()).isEqualTo("root.ao[0].ds[0].ZU");
            });
            assertThat(snapshot.standings()).containsExactly(
                    new LeagueTableEntry(1, 64, "Estrela do Sul", 9, 3, 3, 0, 0, 7, 2, 5),
                    new LeagueTableEntry(2, 21, "Estrela do Sul", 4, 3, 1, 1, 1, 3, 4, -1));

            assertThatThrownBy(() -> adapter.read(JDK, game.pid(), "Estrela do Sul"))
                    .isInstanceOf(IOException.class).hasMessageContaining("identificador");
            assertThat(adapter.read(JDK, game.pid(), "RIVAL").club().getId()).isEqualTo(64);

            var other = adapter.read(JDK, game.pid(), "Atlético");
            assertThat(other.league()).isEmpty();
            assertThat(other.standings()).isEmpty();
            assertThat(game.isAlive()).isTrue();
        } finally {
            game.destroyForcibly();
            game.waitFor(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void agentAndLauncherCanLoadOnJava8() throws IOException {
        for (String type : new String[] {"LiveEditorAgent", "AttachLauncher"}) {
            try (var input = new DataInputStream(getClass().getResourceAsStream("agent/" + type + ".class"))) {
                assertThat(input.readInt()).isEqualTo(0xCAFEBABE);
                input.readUnsignedShort();
                assertThat(input.readUnsignedShort()).isEqualTo(52);
            }
        }
    }

    private static void awaitFixture(Process game, Path ready) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (game.isAlive() && !Files.exists(ready) && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertThat(ready).exists();
    }
}
