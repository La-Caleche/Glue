package fr.lacaleche.glue.runs.gradle.internal;

import org.gradle.api.GradleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientTestIndexTest {

    private static final ClientTestIndex INDEX = new ClientTestIndex(List.of(
            new DiscoveredTest("film", "mod.FilmTest", true),
            new DiscoveredTest("inventory", "mod.InventoryClientTest", false),
            new DiscoveredTest("iris-hud", "mod.render.Tests$IrisHud", false),
            new DiscoveredTest("options", "mod.OptionsTest", false),
            new DiscoveredTest("options", "mod.video.OptionsTest", false)));

    @TempDir
    Path folder;

    @Test
    void autoLeavesOutTheExplicitTestsAndAllDoesNot() {
        assertEquals(List.of("inventory", "iris-hud", "options", "options"), names("auto"));
        assertEquals(List.of("film", "inventory", "iris-hud", "options", "options"), names("all"));
        assertEquals(names("all"), names("*"));
    }

    @Test
    void autoIsRefusedWhenEveryTestIsExplicit() {
        ClientTestIndex films = new ClientTestIndex(List.of(new DiscoveredTest("film", "mod.FilmTest", true)));

        GradleException refusal = assertThrows(GradleException.class, () -> films.select(List.of("auto")));

        assertTrue(refusal.getMessage().endsWith("--tests: film"), refusal.getMessage());
        assertThrows(GradleException.class, () -> films.select(List.of("auto,film")));
        assertEquals(films.tests(), films.select(List.of("all")));
    }

    @Test
    void aTestIsNamedByItsShortNameItsClassOrItsFullClass() {
        assertEquals(List.of("film"), names("film"));
        assertEquals(List.of("film"), names("FilmTest"));
        assertEquals(List.of("film"), names("mod.FilmTest"));
        assertEquals(List.of("iris-hud"), names("Tests$IrisHud"));
    }

    @Test
    void aWildcardStandsForAnyCharactersAndTheRestIsLiteral() {
        assertEquals(List.of("inventory", "iris-hud"), names("i*"));
        assertEquals(List.of("iris-hud"), names("*IrisHud"));
        assertEquals(List.of("iris-hud"), names("mod.render.*"));
        assertThrows(GradleException.class, () -> INDEX.select(List.of("modXFilm*")));
    }

    @Test
    void commasAndRepeatedOptionsKeepTheirOrderAndNameATestOnce() {
        assertEquals(List.of("iris-hud", "film"), names("iris-hud, film", "film", "FilmTest"));
    }

    @Test
    void aNameTwoTestsShareIsRefusedWithTheirClasses() {
        GradleException refusal = assertThrows(GradleException.class, () -> INDEX.select(List.of("options")));

        assertTrue(refusal.getMessage().contains("mod.OptionsTest, mod.video.OptionsTest"), refusal.getMessage());
        assertEquals(List.of("options"), names("mod.video.OptionsTest"));
        assertEquals(List.of("options", "options"), names("option*"));
    }

    @Test
    void anUnknownNameIsRefusedWithTheNamesThereAre() {
        GradleException refusal = assertThrows(GradleException.class, () -> INDEX.select(List.of("film,filn")));

        assertTrue(refusal.getMessage().contains("'filn'"), refusal.getMessage());
        assertTrue(refusal.getMessage().contains("film, inventory, iris-hud"), refusal.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "film,", ",film", "film,,inventory"})
    void anEmptyNameIsRefused(String selector) {
        GradleException refusal = assertThrows(GradleException.class, () -> INDEX.select(List.of(selector)));

        assertTrue(refusal.getMessage().contains("must not be empty"), refusal.getMessage());
    }

    @Test
    void theIndexIsReadInTheOrderOfTheNames() throws IOException {
        ClientTestIndex index = ClientTestIndex.read(this.index("""
                # name\tbinaryName\texplicitOnly
                options\tmod.OptionsTest\tfalse

                film\tmod.FilmTest\ttrue
                """));

        assertEquals(List.of(new DiscoveredTest("film", "mod.FilmTest", true),
                new DiscoveredTest("options", "mod.OptionsTest", false)), index.tests());
    }

    @ParameterizedTest
    @ValueSource(strings = {"film\tmod.FilmTest", "film\tmod.FilmTest\tyes", "film\tmod.FilmTest\ttrue\tmore", "film"})
    void aMalformedLineIsRefusedAndQuoted(String line) throws IOException {
        Path file = this.index(line + "\n");

        GradleException refusal = assertThrows(GradleException.class, () -> ClientTestIndex.read(file));

        assertTrue(refusal.getMessage().endsWith(line), refusal.getMessage());
    }

    @Test
    void anIndexThatIsMissingOrHoldsNoTestIsRefused() throws IOException {
        Path empty = this.index("# name\tbinaryName\texplicitOnly\n");

        assertThrows(GradleException.class, () -> ClientTestIndex.read(empty));
        assertThrows(GradleException.class, () -> ClientTestIndex.read(this.folder.resolve("none.tsv")));
    }

    private Path index(String text) throws IOException {
        return Files.writeString(this.folder.resolve("client-tests.tsv"), text);
    }

    private static List<String> names(String... selectors) {
        return INDEX.select(List.of(selectors)).stream().map(DiscoveredTest::name).toList();
    }
}
