package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.ClientTestIndex;
import fr.lacaleche.glue.runs.gradle.internal.DiscoveredTest;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

/** Prints the client tests the last compilation found. */
@DisableCachingByDefault(because = "It only prints")
public abstract class ListClientTests extends DefaultTask {

    @Internal
    public abstract RegularFileProperty getIndex();

    @TaskAction
    public void list() {
        for (DiscoveredTest test : ClientTestIndex.read(this.getIndex().get().getAsFile().toPath()).tests()) {
            this.getLogger().lifecycle("{}{} -> {}", test.name(), test.explicitOnly() ? " [explicit]" : "",
                    test.binaryName());
        }
    }
}
