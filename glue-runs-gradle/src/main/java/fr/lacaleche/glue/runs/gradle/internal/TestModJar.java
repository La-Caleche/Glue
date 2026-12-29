package fr.lacaleche.glue.runs.gradle.internal;

import groovy.json.JsonOutput;
import org.gradle.api.GradleException;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

/**
 * The test mod as one launch loads it: the compiled classes and resources, and a descriptor that names the selected
 * tests alone. The compiled descriptor is never rewritten, since two tasks can select different tests from it.
 */
public final class TestModJar {

    private static final String DESCRIPTOR = "fabric.mod.json";
    private static final String ENTRYPOINT = "fabric-client-gametest";

    private TestModJar() {
    }

    public static void write(Path jar, Map<String, Object> descriptor, List<DiscoveredTest> tests, List<Path> outputs)
            throws IOException {
        Files.createDirectories(jar.getParent());
        try (JarOutputStream stream = new JarOutputStream(new BufferedOutputStream(Files.newOutputStream(jar)))) {
            stream.putNextEntry(new JarEntry(DESCRIPTOR));
            stream.write((JsonOutput.prettyPrint(JsonOutput.toJson(naming(descriptor, tests))) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            stream.closeEntry();

            Set<String> written = new HashSet<>(Set.of(DESCRIPTOR));
            for (Path output : outputs) copy(output, stream, written);
        }
    }

    private static Map<String, Object> naming(Map<String, Object> descriptor, List<DiscoveredTest> tests) {
        Map<String, Object> entrypoints = new LinkedHashMap<>();
        if (descriptor.get("entrypoints") instanceof Map<?, ?> declared) {
            declared.forEach((key, value) -> entrypoints.put(key.toString(), value));
        }
        entrypoints.put(ENTRYPOINT, tests.stream().map(DiscoveredTest::binaryName).toList());

        Map<String, Object> named = new LinkedHashMap<>(descriptor);
        named.put("entrypoints", entrypoints);
        return named;
    }

    private static void copy(Path output, JarOutputStream stream, Set<String> written) throws IOException {
        if (!Files.isDirectory(output)) return;

        List<Path> files;
        try (Stream<Path> found = Files.walk(output)) {
            files = found.filter(Files::isRegularFile).sorted().toList();
        }
        for (Path file : files) {
            String name = output.relativize(file).toString().replace('\\', '/');
            if (name.equals(DESCRIPTOR)) continue;
            if (!written.add(name)) throw new GradleException("Duplicate test-mod resource: " + name);
            stream.putNextEntry(new JarEntry(name));
            Files.copy(file, stream);
            stream.closeEntry();
        }
    }
}
