package fr.lacaleche.glue.runs.gradle.internal;

import org.gradle.api.GradleException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The client tests that glue-gametest's annotation processor found while javac compiled them. */
public record ClientTestIndex(List<DiscoveredTest> tests) {

    /** Where the processor writes, under the compiled classes. */
    public static final String PATH = "META-INF/glue/client-tests.tsv";

    /** Every test that is not explicit only. */
    public static final String AUTO = "auto";

    /**
     * The tests the selectors name, each once, in the order of the selectors. A selector is {@code auto}, {@code all},
     * a short name, a class name with or without its package, or any of those names with {@code *} wildcards; commas
     * separate several in one.
     *
     * @throws GradleException when a selector is empty, matches nothing, or names several tests without a wildcard
     */
    public List<DiscoveredTest> select(List<String> selectors) {
        Set<DiscoveredTest> selected = new LinkedHashSet<>();
        for (String argument : selectors) {
            for (String selector : argument.split(",", -1)) selected.addAll(this.matching(selector.trim()));
        }
        return List.copyOf(selected);
    }

    private List<DiscoveredTest> matching(String selector) {
        if (selector.isEmpty()) throw new GradleException("Client test selectors must not be empty");
        if (selector.equals(AUTO)) return this.automatic();
        if (selector.equals("all")) return this.tests;

        Pattern pattern = Pattern.compile(Pattern.quote(selector).replace("*", "\\E.*\\Q"));
        List<DiscoveredTest> matches = this.tests.stream()
                .filter(test -> pattern.matcher(test.name()).matches() || pattern.matcher(test.binaryName()).matches()
                        || pattern.matcher(test.simpleName()).matches())
                .toList();
        if (matches.isEmpty()) {
            throw new GradleException("No client test matches '" + selector + "'. Available: "
                    + this.names() + ". Use listClientTests for class names.");
        }
        if (matches.size() > 1 && selector.indexOf('*') < 0) {
            throw new GradleException("Ambiguous client test '" + selector + "': "
                    + matches.stream().map(DiscoveredTest::binaryName).collect(Collectors.joining(", "))
                    + ". Select a fully qualified class name.");
        }
        return matches;
    }

    private List<DiscoveredTest> automatic() {
        List<DiscoveredTest> automatic = this.tests.stream().filter(test -> !test.explicitOnly()).toList();
        if (automatic.isEmpty()) {
            throw new GradleException("Every client test runs only when it is named. Name one with --tests: "
                    + this.names());
        }
        return automatic;
    }

    private String names() {
        return this.tests.stream().map(DiscoveredTest::name).collect(Collectors.joining(", "));
    }

    private static DiscoveredTest parse(String line) {
        String[] fields = line.split("\t", -1);
        if (fields.length != 3 || !(fields[2].equals("true") || fields[2].equals("false"))) {
            throw new GradleException("Malformed client test index entry: " + line);
        }
        return new DiscoveredTest(fields[0], fields[1], fields[2].equals("true"));
    }

    /** Reads the index, in the order of the names. */
    public static ClientTestIndex read(Path file) {
        if (!Files.isRegularFile(file)) throw new GradleException("No client test was compiled: there is no " + file);
        List<DiscoveredTest> tests = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank() && !line.startsWith("#")) tests.add(parse(line));
            }
        } catch (IOException exception) {
            throw new GradleException("Could not read the client test index " + file, exception);
        }
        if (tests.isEmpty()) throw new GradleException("No public FabricClientGameTest was found by the compilation");
        tests.sort(Comparator.comparing(DiscoveredTest::name).thenComparing(DiscoveredTest::binaryName));
        return new ClientTestIndex(List.copyOf(tests));
    }
}
