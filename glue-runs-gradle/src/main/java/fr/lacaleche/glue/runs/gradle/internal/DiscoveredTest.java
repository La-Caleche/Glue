package fr.lacaleche.glue.runs.gradle.internal;

/** One line of the index: a test's short name, its class, and whether it runs only when it is named. */
public record DiscoveredTest(String name, String binaryName, boolean explicitOnly) {

    String simpleName() {
        return this.binaryName.substring(this.binaryName.lastIndexOf('.') + 1);
    }
}
