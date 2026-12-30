package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.RunFolders;
import net.fabricmc.loom.api.LoomGradleExtensionAPI;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.Directory;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.TaskProvider;

import java.io.File;
import java.util.List;

/**
 * The runs of the game a mod declares. Applied after Fabric Loom, it gives Loom's {@code client} and {@code server}
 * their {@link RunFolders folder}, and IntelliJ's launches theirs; everything else is asked for in the {@code glueRuns}
 * block.
 */
public class GlueRunsPlugin implements Plugin<Project> {

    private static final String MOVE_LAUNCHES = "moveLaunches";

    @Override
    public void apply(Project project) {
        LoomGradleExtensionAPI loom = project.getExtensions().findByType(LoomGradleExtensionAPI.class);
        if (loom == null) throw new IllegalStateException("Apply Fabric Loom before fr.lacaleche.glue.runs");

        project.getExtensions().create("glueRuns", GlueRunsExtension.class, project, loom);
        for (String side : List.of("client", "server")) {
            loom.getRuns().named(side, run -> run.getRunDirectory().set(folder(project, loom, side)));
        }
        moveLaunches(project);
    }

    /** At an import, IntelliJ asks for Loom's task, and for no other: ours follows it. */
    private static void moveLaunches(Project project) {
        TaskProvider<Task> written = project.getTasks().named("ideaSyncTask");
        TaskProvider<MoveLaunches> moved = project.getTasks().register(MOVE_LAUNCHES, MoveLaunches.class, task -> {
            task.setDescription("Moves the launches of IntelliJ to .run, where it finds them from a linked project too");
            task.dependsOn(written);
            task.getLaunches().from(project.provider(() -> written.get().getOutputs().getFiles()));
            task.getRootFolder().set(project.getRootProject().getProjectDir());
            task.getProjectPath().set(project.getPath());
            task.getProjectPaths().set(project.provider(() -> project.getRootProject().getAllprojects().stream()
                    .filter(other -> other.getTasks().getNames().contains(MOVE_LAUNCHES))
                    .map(Project::getPath).toList()));
        });
        written.configure(task -> {
            // Else Gradle takes it for up to date at the next import, and writes nothing.
            task.doNotTrackState("Its files are moved once written");
            task.finalizedBy(moved);
        });
    }

    private static Provider<Directory> folder(Project project, LoomGradleExtensionAPI loom, String side) {
        File root = project.getRootProject().getProjectDir();
        Provider<String> shared = project.getProviders().gradleProperty(RunFolders.PROPERTY).orElse("");
        return project.getLayout().dir(shared.map(folder -> RunFolders.of(root, folder, side,
                // Loom knows it once the project is evaluated.
                () -> loom.getMinecraftVersion().get())));
    }
}
