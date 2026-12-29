package fr.lacaleche.glue.runs.gradle.internal;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RunFoldersTest {

    @TempDir
    File root;
    /** Another tree than the project's, as another drive is. */
    @TempDir
    File shared;

    @Test
    void theSharedFolderHoldsOneFolderPerSideAndVersion() {
        assertEquals(new File(this.shared, "client-26.3"),
                RunFolders.of(this.root, this.shared.getPath(), "client", () -> "26.3"));
        assertEquals(new File(this.shared, "server-26.4"),
                RunFolders.of(this.root, this.shared.getPath(), "server", () -> "26.4"));
    }

    @Test
    void aTrailingSlashOrSpaceChangesNothing() {
        File expected = new File(this.shared, "client-26.3");

        assertEquals(expected, RunFolders.of(this.root, this.shared.getPath() + "/", "client", () -> "26.3"));
        assertEquals(expected, RunFolders.of(this.root, this.shared.getPath() + " ", "client", () -> "26.3"));
        assertEquals(expected, RunFolders.of(this.root, this.shared.getPath().replace('\\', '/') + "/", "client", () -> "26.3"));
    }

    @Test
    void aRelativeFolderStartsFromTheRootProject() {
        assertEquals(new File(this.root, "../runs/client-26.3"), RunFolders.of(this.root, "../runs", "client", () -> "26.3"));
    }

    @Test
    void withoutASharedFolderEachSideHasItsOwnUnderRunWhateverTheVersion() {
        assertEquals(new File(this.root, "run/client"), RunFolders.of(this.root, "", "client", Assertions::fail));
        assertEquals(new File(this.root, "run/server"), RunFolders.of(this.root, " ", "server", Assertions::fail));
    }
}
