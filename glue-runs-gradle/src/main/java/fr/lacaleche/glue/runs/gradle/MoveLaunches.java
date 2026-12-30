package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.LaunchFolder;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

import java.io.IOException;
import java.util.List;

/** Moves the launches Loom wrote for IntelliJ to the {@link LaunchFolder}. */
@DisableCachingByDefault(because = "It only moves files")
public abstract class MoveLaunches extends DefaultTask {

    @Internal
    public abstract ConfigurableFileCollection getLaunches();

    @Internal
    public abstract DirectoryProperty getRootFolder();

    @Internal
    public abstract Property<String> getProjectPath();

    /** The paths of the projects of the build that have this task. */
    @Internal
    public abstract ListProperty<String> getProjectPaths();

    @TaskAction
    public void move() throws IOException {
        LaunchFolder folder = new LaunchFolder(this.getRootFolder().get().getAsFile());
        String project = this.getProjectPath().get();
        List<String> projects = this.getProjectPaths().get();
        // By one alone: Gradle runs the tasks of several projects at once.
        if (project.equals(projects.getFirst())) folder.forgetAllBut(projects);

        for (String name : folder.replace(project, this.getLaunches().getFiles())) {
            this.getLogger().warn(".run/{} was made by hand and stays: the launch of the same name is not written", name);
        }
    }
}
