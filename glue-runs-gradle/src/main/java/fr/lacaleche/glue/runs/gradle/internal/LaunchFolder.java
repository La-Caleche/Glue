package fr.lacaleche.glue.runs.gradle.internal;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The folder {@code .run} of the root project. IntelliJ reads a launch there when the mod is opened alone, and when it is
 * linked in another project, whose {@code .idea} is then the only one it reads.
 *
 * <p>The projects of a build share this folder, and the user can add launches of their own: each project keeps beside its
 * launches the list of those it wrote, and never touches another file.
 */
public final class LaunchFolder {

    private static final String LIST = ".glue-runs";

    private final Path folder;
    private final String rootProject;

    public LaunchFolder(File rootProject) {
        this.folder = rootProject.toPath().resolve(".run");
        this.rootProject = rootProject.getAbsolutePath().replace('\\', '/')
                .replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
    }

    /**
     * Moves the launches of a project here, in place of those it had.
     *
     * @param project  its Gradle path
     * @param launches the files Loom wrote for IntelliJ
     * @return the names already taken by a launch of the user, which stays: Loom's is dropped
     */
    public List<String> replace(String project, Collection<File> launches) throws IOException {
        Path list = this.list(project);
        List<String> before = Files.exists(list) ? Files.readAllLines(list) : List.of();
        if (launches.isEmpty() && before.isEmpty()) return List.of();

        Map<String, String> after = new TreeMap<>();
        for (File launch : launches) {
            // From here IntelliJ would take its own project, which may be another.
            String content = Files.readString(launch.toPath()).replace("$PROJECT_DIR$", this.rootProject);
            after.put(launch.getName().replaceFirst("\\.xml$", ".run.xml"), content);
            Files.delete(launch.toPath());
        }

        for (String name : before) {
            if (!after.containsKey(name)) Files.deleteIfExists(this.folder.resolve(name));
        }
        List<String> taken = after.keySet().stream()
                .filter(name -> !before.contains(name) && Files.exists(this.folder.resolve(name)))
                .toList();
        taken.forEach(after::remove);
        if (after.isEmpty()) Files.deleteIfExists(list);
        else this.write(list, after);
        return taken;
    }

    /** Takes away the launches of the projects that are not among these: they left the build, or no longer write any here. */
    public void forgetAllBut(Collection<String> projects) throws IOException {
        if (!Files.exists(this.folder)) return;

        List<Path> kept = projects.stream().map(this::list).toList();
        List<Path> gone = new ArrayList<>();
        try (DirectoryStream<Path> lists = Files.newDirectoryStream(this.folder, LIST + "*")) {
            for (Path list : lists) {
                if (!kept.contains(list)) gone.add(list);
            }
        }
        for (Path list : gone) {
            for (String name : Files.readAllLines(list)) Files.deleteIfExists(this.folder.resolve(name));
            Files.delete(list);
        }
    }

    private void write(Path list, Map<String, String> launches) throws IOException {
        Files.createDirectories(this.folder);
        // They hold paths of this computer.
        Path ignored = this.folder.resolve(".gitignore");
        if (!Files.exists(ignored)) Files.writeString(ignored, "*\n");

        // First: a launch that is not in it is the user's.
        Files.write(list, launches.keySet());
        for (Map.Entry<String, String> launch : launches.entrySet()) {
            Files.writeString(this.folder.resolve(launch.getKey()), launch.getValue());
        }
    }

    private Path list(String project) {
        return this.folder.resolve(project.equals(":") ? LIST : LIST + project.replace(':', '_'));
    }
}
