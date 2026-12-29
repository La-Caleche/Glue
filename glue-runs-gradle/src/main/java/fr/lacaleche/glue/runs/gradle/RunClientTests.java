package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.ClientTestIndex;
import fr.lacaleche.glue.runs.gradle.internal.DiscoveredTest;
import fr.lacaleche.glue.runs.gradle.internal.TestModJar;
import groovy.json.JsonSlurper;
import net.fabricmc.loom.api.RunConfiguration;
import net.fabricmc.loom.task.RunGameTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.options.Option;
import org.gradle.work.DisableCachingByDefault;

import javax.inject.Inject;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Launches the game through Loom, in a folder emptied first, with a test mod that holds the selected tests alone. */
@DisableCachingByDefault(because = "It launches the game")
public abstract class RunClientTests extends RunGameTask {

    @Inject
    public RunClientTests(RunConfiguration run) {
        super(run);
        this.getSelectors().convention(List.of(ClientTestIndex.AUTO));
        this.doNotTrackState("It launches the game");
    }

    @Override
    public void exec() {
        List<DiscoveredTest> tests = ClientTestIndex.read(this.getIndex().get().getAsFile().toPath())
                .select(this.getSelectors().get());
        @SuppressWarnings("unchecked")
        Map<String, Object> descriptor = (Map<String, Object>) new JsonSlurper()
                .parse(this.getDescriptor().get().getAsFile());

        this.getFileSystem().delete(spec -> spec.delete(this.getGameFolder()));
        this.getFileSystem().copy(spec -> {
            spec.from(this.getAssets());
            spec.into(this.getGameFolder());
            spec.exclude("**/README.md", "**/.gitkeep");
        });
        try {
            TestModJar.write(this.getTestModJar().get().getAsFile().toPath(), descriptor, tests,
                    this.getTestOutputs().getFiles().stream().map(File::toPath).toList());
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not write the test mod " + this.getTestModJar().get(), exception);
        }

        this.getLogger().lifecycle("Selected client tests: {}",
                tests.stream().map(DiscoveredTest::name).collect(Collectors.joining(", ")));
        this.getLogger().lifecycle("Test assets: {} -> {}", this.getAssets().get(), this.getGameFolder().get());
        super.exec();
    }

    @Internal
    public abstract ListProperty<String> getSelectors();

    @Option(option = "tests", description = "Client test names, class names or * patterns; repeat or separate with "
            + "commas (default: auto)")
    public void selectTests(List<String> selectors) {
        this.getSelectors().set(selectors);
    }

    @Internal
    public abstract RegularFileProperty getIndex();

    /** The test mod's compiled {@code fabric.mod.json}. */
    @Internal
    public abstract RegularFileProperty getDescriptor();

    @Internal
    public abstract ConfigurableFileCollection getTestOutputs();

    /** Copied into the game folder before the launch: options, shaderpacks, worlds. It may not exist. */
    @Internal
    public abstract DirectoryProperty getAssets();

    @Internal
    public abstract DirectoryProperty getGameFolder();

    @Internal
    public abstract RegularFileProperty getTestModJar();

    @Inject
    protected abstract FileSystemOperations getFileSystem();
}
