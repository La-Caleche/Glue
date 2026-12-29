package fr.lacaleche.glue.runs.gradle.internal;

import java.io.File;
import java.util.function.Supplier;

/**
 * Where the game runs: in the project, or in a folder every mod shares. The shared one holds a folder per Minecraft
 * version, because opening a world in a newer game converts it for good.
 */
public final class RunFolders {

    /** The Gradle property that names the shared folder, meant for a user's own Gradle home. */
    public static final String PROPERTY = "lc.occamy.runs";

    private RunFolders() {
    }

    /** {@code <shared>/<side>-<minecraft>}, or {@code run/<side>} of the project when {@code shared} is blank. */
    public static File of(File rootProject, String shared, String side, Supplier<String> minecraft) {
        if (shared.isBlank()) return new File(rootProject, "run/" + side);

        File folder = new File(shared.trim());
        if (!folder.isAbsolute()) folder = new File(rootProject, shared.trim());
        return new File(folder, side + "-" + minecraft.get());
    }
}
