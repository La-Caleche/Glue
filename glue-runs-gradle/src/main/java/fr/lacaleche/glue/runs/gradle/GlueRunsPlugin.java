package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.RunFolders;
import net.fabricmc.loom.api.LoomGradleExtensionAPI;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.Directory;
import org.gradle.api.provider.Provider;

import java.io.File;
import java.util.List;

/**
 * The runs of the game a mod declares. Applied after Fabric Loom, it gives Loom's {@code client} and {@code server}
 * their {@link RunFolders folder}; everything else is asked for in the {@code glueRuns} block.
 */
public class GlueRunsPlugin implements Plugin<Project> {

    @Override
    public void apply(Project project) {
        LoomGradleExtensionAPI loom = project.getExtensions().findByType(LoomGradleExtensionAPI.class);
        if (loom == null) throw new IllegalStateException("Apply Fabric Loom before fr.lacaleche.glue.runs");

        project.getExtensions().create("glueRuns", GlueRunsExtension.class, project, loom);
        for (String side : List.of("client", "server")) {
            loom.getRuns().named(side, run -> run.getRunDirectory().set(folder(project, loom, side)));
        }
    }

    private static Provider<Directory> folder(Project project, LoomGradleExtensionAPI loom, String side) {
        File root = project.getRootProject().getProjectDir();
        Provider<String> shared = project.getProviders().gradleProperty(RunFolders.PROPERTY).orElse("");
        return project.getLayout().dir(shared.map(folder -> RunFolders.of(root, folder, side,
                // Loom knows it once the project is evaluated.
                () -> loom.getMinecraftVersion().get())));
    }
}
