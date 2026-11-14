package fr.lacaleche.glue.client.file;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * An implementation of communicating to the OS to open a file dialog.
 */
public interface FileDialogInterface {
    void init() throws Exception;

    /**
     * Releases whatever the implementation acquired in {@link #init()} &mdash; native state, a
     * dialog thread &mdash; when the client shuts down. Called once, on the client thread, and only
     * on an implementation that initialized successfully. The default does nothing, for an
     * implementation that holds nothing.
     */
    default void shutdown() {
    }

    CompletableFuture<Optional<String>> showSaveDialog(@Nullable String defaultPath,
                                                       @Nullable String defaultName, FileDialogs.FileFilter... filters);

    CompletableFuture<Optional<String>> showOpenDialog(@Nullable String defaultPath, FileDialogs.FileFilter... filters);

    /**
     * Opens a dialog that accepts several files at once. The list holds at least one path, in the
     * order the OS gave them; an empty {@link Optional} means the user cancelled.
     */
    CompletableFuture<Optional<List<String>>> showOpenMultipleDialog(@Nullable String defaultPath,
                                                                    FileDialogs.FileFilter... filters);

    CompletableFuture<Optional<String>> showOpenFolderDialog(@Nullable String defaultPath);
}
