package fr.lacaleche.glue.runs.gradle.internal;

import groovy.json.JsonSlurper;
import org.gradle.api.GradleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TestModJarTest {

    private static final List<DiscoveredTest> TESTS = List.of(new DiscoveredTest("film", "mod.FilmTest", true));

    @TempDir
    Path folder;

    @Test
    void holdsTheOutputsAndADescriptorThatNamesTheSelectedTestsAlone() throws IOException {
        Path classes = this.file("classes", "mod/FilmTest.class");
        Path resources = this.file("resources", "fabric.mod.json");
        this.file("resources", "assets/mod/icon.png");
        Path jar = this.folder.resolve("mods/clientTest.jar");
        Map<String, Object> descriptor = Map.of("id", "mod-tests", "entrypoints",
                Map.of("client", List.of("mod.Client"), "fabric-client-gametest", List.of("mod.Stale")));

        TestModJar.write(jar, descriptor, TESTS, List.of(classes, resources, this.folder.resolve("none")));

        try (JarFile written = new JarFile(jar.toFile());
             InputStream json = written.getInputStream(written.getEntry("fabric.mod.json"))) {
            assertEquals(List.of("fabric.mod.json", "mod/FilmTest.class", "assets/mod/icon.png"),
                    written.stream().map(ZipEntry::getName).toList());
            assertEquals(Map.of("id", "mod-tests", "entrypoints",
                    Map.of("client", List.of("mod.Client"), "fabric-client-gametest", List.of("mod.FilmTest"))),
                    new JsonSlurper().parse(json));
        }
    }

    @Test
    void aFileTwoOutputsHoldIsRefused() throws IOException {
        Path classes = this.file("classes", "lang.json");
        Path resources = this.file("resources", "lang.json");

        assertThrows(GradleException.class, () -> TestModJar.write(this.folder.resolve("mod.jar"),
                Map.of("id", "mod-tests"), TESTS, List.of(classes, resources)));
    }

    /** Writes a file that holds its own name, and gives back the output folder it is in. */
    private Path file(String output, String name) throws IOException {
        Path root = this.folder.resolve(output);
        Files.createDirectories(root.resolve(name).getParent());
        Files.writeString(root.resolve(name), name);
        return root;
    }
}
