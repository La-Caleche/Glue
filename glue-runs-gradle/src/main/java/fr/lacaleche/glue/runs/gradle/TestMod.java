package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.ClientTestIndex;
import groovy.json.JsonSlurper;
import net.fabricmc.loom.api.LoomGradleExtensionAPI;
import net.fabricmc.loom.api.RunConfiguration;
import net.fabricmc.loom.api.fabricapi.FabricApiExtension;
import net.fabricmc.loom.configuration.ide.RunConfigSettings;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ExternalModuleDependency;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.file.Directory;
import org.gradle.api.file.FileCollection;
import org.gradle.api.file.RegularFile;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.language.base.plugins.LifecycleBasePlugin;
import org.gradle.language.jvm.tasks.ProcessResources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * The mod of {@code src/test/e2e}, which holds a mod's client tests, and the tasks that list them and launch the game
 * with them.
 */
final class TestMod {

    private static final String FOLDER = "src/test/e2e";

    private final Project project;
    private final LoomGradleExtensionAPI loom;
    private final ClientTestSettings settings;
    private final String id;
    private final SourceSet sourceSet;
    private final TaskProvider<JavaCompile> compile;
    private final Provider<RegularFile> index;

    private TestMod(Project project, LoomGradleExtensionAPI loom, ClientTestSettings settings, String id,
                    SourceSet sourceSet) {
        this.project = project;
        this.loom = loom;
        this.settings = settings;
        this.id = id;
        this.sourceSet = sourceSet;
        this.compile = project.getTasks().named(sourceSet.getCompileJavaTaskName(), JavaCompile.class);
        this.index = this.compile.flatMap(task -> task.getDestinationDirectory().file(ClientTestIndex.PATH));
    }

    void registerList() {
        this.project.getTasks().register("listClientTests", ListClientTests.class, task -> {
            task.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
            task.setDescription("Lists the Fabric client tests without starting Minecraft");
            task.dependsOn(this.compile);
            task.getIndex().set(this.index);
        });
    }

    /**
     * @param stack     what the game runs with, for the task's description
     * @param classpath what the launch loads besides the test mod and its dependencies
     */
    void registerLaunch(String name, String stack, FileCollection classpath) {
        Provider<Directory> folder = this.project.getLayout().getBuildDirectory().dir("run/" + name);
        Provider<RegularFile> jar = this.project.getLayout().getBuildDirectory()
                .file("client-test-mods/" + name + ".jar");
        RunConfigSettings run = this.createRun(name, folder);
        this.project.getTasks().register(name, RunClientTests.class, (RunConfiguration) run).configure(task -> {
            task.setGroup(LifecycleBasePlugin.VERIFICATION_GROUP);
            task.setDescription("Runs the Fabric client tests " + stack + "; --tests selects scenarios");
            task.dependsOn("configureClientLaunch", this.sourceSet.getClassesTaskName());
            task.getIndex().set(this.index);
            task.getDescriptor().fileProvider(this.project.getTasks()
                    .named(this.sourceSet.getProcessResourcesTaskName(), ProcessResources.class)
                    .map(resources -> new File(resources.getDestinationDir(), "fabric.mod.json")));
            task.getTestOutputs().from(this.sourceSet.getOutput());
            task.getAssets().set(this.project.file("src/test/assets"));
            task.getGameFolder().set(folder);
            task.getTestModJar().set(jar);
            // The jar stands for the compiled test mod, which the client's own classpath may hold too.
            task.setClasspath(this.sourceSet.getRuntimeClasspath().plus(classpath).minus(this.sourceSet.getOutput())
                    .plus(this.project.files(jar)));
            task.getTimeout().set(this.settings.getTimeout());
        });
    }

    /** Not one of Loom's declared runs, which would each get a launch in the IDE and a run task. */
    private RunConfigSettings createRun(String name, Provider<Directory> folder) {
        RunConfigSettings run = this.project.getObjects().newInstance(RunConfigSettings.class, this.project, name);
        run.inherit(this.loom.getRuns().getByName("client"));
        run.getSourceSet().set(this.sourceSet.getName());
        run.getRunDirectory().set(folder);
        run.getSystemProperties().put("fabric.client.gametest", "");
        run.getSystemProperties().put("fabric.client.gametest.modid", this.id);
        run.getSystemProperties().put("fabric.client.gametest.testModResourcesPath",
                this.project.file(FOLDER + "/resources").getAbsolutePath());
        // Streams the game profiler's zones to a Tracy viewer.
        if (this.project.getProviders().gradleProperty("tracy").isPresent()) run.getProgramArguments().add("--tracy");
        return run;
    }

    private static String readId(File descriptor) {
        if (!descriptor.isFile()) throw new GradleException("clientTests() needs the test mod's " + descriptor);
        if (new JsonSlurper().parse(descriptor) instanceof Map<?, ?> mod && mod.get("id") instanceof String id) return id;
        throw new GradleException("The test mod has no id in " + descriptor);
    }

    /** The version the plugin was published with, which is Glue's. */
    private static String glueVersion() {
        Properties version = new Properties();
        try (InputStream stream = TestMod.class.getResourceAsStream("version.properties")) {
            version.load(stream);
        } catch (IOException exception) {
            throw new GradleException("Could not read the plugin's own version", exception);
        }
        return version.getProperty("glue");
    }

    static TestMod create(Project project, LoomGradleExtensionAPI loom, ClientTestSettings settings) {
        String id = readId(project.file(FOLDER + "/resources/fabric.mod.json"));
        project.getExtensions().getByType(FabricApiExtension.class).configureTests(tests -> {
            tests.getCreateSourceSet().set(true);
            tests.getModId().set(id);
            tests.getEnableGameTests().set(false);
            // Loom's own task takes no choice of tests.
            tests.getEnableClientGameTests().set(false);
        });
        SourceSet sourceSet = project.getExtensions().getByType(SourceSetContainer.class).getByName("gametest");
        sourceSet.getJava().setSrcDirs(List.of(FOLDER + "/java"));
        sourceSet.getResources().setSrcDirs(List.of(FOLDER + "/resources"));

        DependencyHandler dependencies = project.getDependencies();
        String helpers = "fr.lacaleche.glue:glue-gametest:" + glueVersion();
        dependencies.add(sourceSet.getImplementationConfigurationName(), helpers);
        ExternalModuleDependency processor = (ExternalModuleDependency) dependencies.create(helpers);
        processor.setTransitive(false);
        dependencies.add(sourceSet.getAnnotationProcessorConfigurationName(), processor);
        return new TestMod(project, loom, settings, id, sourceSet);
    }
}
