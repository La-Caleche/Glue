package fr.lacaleche.glue.runs.gradle.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LaunchFolderTest {

    @TempDir
    Path temporary;
    private Path root;
    private LaunchFolder folder;

    @BeforeEach
    void makeAProject() throws IOException {
        this.root = Files.createDirectory(this.temporary.resolve("Fire & Ice"));
        this.folder = new LaunchFolder(this.root.toFile());
    }

    @Test
    void movesALaunchAndNamesItsProjectInFull() throws IOException {
        File written = this.loomWrites("Mod", "path=$PROJECT_DIR$ run=$PROJECT_DIR$/run/client");

        this.folder.replace(":", List.of(written));

        String path = this.root.toString().replace('\\', '/').replace("&", "&amp;");
        assertEquals("path=" + path + " run=" + path + "/run/client", this.read("Mod.run.xml"));
        assertFalse(written.exists(), "IntelliJ would show it twice");
    }

    @Test
    void writesALaunchAgainWithWhatChanged() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Mod", "before")));
        this.folder.replace(":", List.of(this.loomWrites("Mod", "after")));

        assertEquals("after", this.read("Mod.run.xml"));
    }

    @Test
    void aLaunchGoesWithItsRun() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Mod", ""), this.loomWrites("Mod_Server", "")));

        this.folder.replace(":", List.of(this.loomWrites("Renamed", "")));
        assertEquals(List.of("Renamed.run.xml"), this.launches());

        this.folder.replace(":", List.of());
        assertEquals(List.of(), this.launches());
        assertFalse(Files.exists(this.root.resolve(".run/.glue-runs")), "a list of nothing");
    }

    @Test
    void aLaunchMadeByHandStays() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Mod", "")));
        Files.writeString(this.root.resolve(".run/Mine.run.xml"), "mine");

        List<String> taken = this.folder.replace(":", List.of(this.loomWrites("Mine", "Loom's"), this.loomWrites("Other", "")));

        assertEquals(List.of("Mine.run.xml"), taken);
        assertEquals("mine", this.read("Mine.run.xml"));
        assertEquals(List.of("Mine.run.xml", "Other.run.xml"), this.launches());
        assertFalse(Files.exists(this.root.resolve(".idea/runConfigurations/Mine.xml")));

        this.folder.replace(":", List.of());
        assertEquals(List.of("Mine.run.xml"), this.launches());
    }

    @Test
    void theProjectsOfABuildLeaveTheLaunchesOfTheOthers() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Root", "")));
        this.folder.replace(":editor", List.of(this.loomWrites("Editor", "")));
        this.folder.replace(":engine:core", List.of(this.loomWrites("Core", "")));

        this.folder.replace(":editor", List.of());

        assertEquals(List.of("Core.run.xml", "Root.run.xml"), this.launches());
    }

    @Test
    void theLaunchesOfAProjectThatLeftTheBuildGoToo() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Root", "")));
        this.folder.replace(":editor", List.of(this.loomWrites("Editor", "")));

        this.folder.forgetAllBut(List.of(":", ":engine"));
        assertEquals(List.of("Root.run.xml"), this.launches());

        Files.writeString(this.root.resolve(".run/Editor.run.xml"), "mine");
        this.folder.forgetAllBut(List.of(":", ":engine"));
        assertEquals(List.of("Editor.run.xml", "Root.run.xml"), this.launches(), "forgotten once");
    }

    @Test
    void keepsItselfOutOfGitUnlessTheUserDecidedOtherwise() throws IOException {
        this.folder.replace(":", List.of(this.loomWrites("Mod", "")));
        assertEquals("*\n", this.read(".gitignore"));

        Files.writeString(this.root.resolve(".run/.gitignore"), "Mod*\n");
        this.folder.replace(":", List.of(this.loomWrites("Mod", "")));
        assertEquals("Mod*\n", this.read(".gitignore"));
    }

    @Test
    void makesNoFolderForNothing() throws IOException {
        this.folder.forgetAllBut(List.of(":"));
        this.folder.replace(":", List.of());

        assertTrue(Files.notExists(this.root.resolve(".run")));
    }

    private File loomWrites(String name, String content) throws IOException {
        Path launches = Files.createDirectories(this.root.resolve(".idea/runConfigurations"));
        return Files.writeString(launches.resolve(name + ".xml"), content).toFile();
    }

    private String read(String name) throws IOException {
        return Files.readString(this.root.resolve(".run").resolve(name));
    }

    private List<String> launches() throws IOException {
        try (Stream<Path> files = Files.list(this.root.resolve(".run"))) {
            return files.map(file -> file.getFileName().toString()).filter(name -> name.endsWith(".run.xml")).sorted().toList();
        }
    }
}
