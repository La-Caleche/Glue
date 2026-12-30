package fr.lacaleche.glue.runs.gradle;

import fr.lacaleche.glue.runs.gradle.internal.LaunchFolder;
import net.fabricmc.loom.api.LoomGradleExtensionAPI;
import net.fabricmc.loom.configuration.ide.RunConfigSettings;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.ExcludeRule;
import org.gradle.api.artifacts.ModuleDependency;
import org.gradle.api.artifacts.VersionCatalog;
import org.gradle.api.artifacts.VersionCatalogsExtension;
import org.gradle.api.internal.TaskInternal;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The block on a project that has Loom, which does not set Minecraft up until the project is evaluated. */
class GlueRunsPluginTest {

    /** Out of the test's folder: Gradle keeps files open in it, which Windows then refuses to delete. */
    private static final File GRADLE_HOME = new File("build/tmp/gradle-home");

    @TempDir
    Path folder;
    private Project project;
    private LoomGradleExtensionAPI loom;
    private GlueRunsExtension runs;

    @BeforeEach
    void applyThePlugin() throws IOException {
        Path resources = Files.createDirectories(this.folder.resolve("src/test/e2e/resources"));
        Files.writeString(resources.resolve("fabric.mod.json"), "{ \"schemaVersion\": 1, \"id\": \"mod-tests\" }");
        this.project = ProjectBuilder.builder().withProjectDir(this.folder.toFile())
                .withGradleUserHomeDir(GRADLE_HOME).build();
        this.project.getPluginManager().apply("net.fabricmc.fabric-loom");
        this.project.getExtensions().add(VersionCatalogsExtension.class, "versionCatalogs", catalogs(this.project));
        this.project.getPluginManager().apply(GlueRunsPlugin.class);
        this.loom = this.project.getExtensions().getByType(LoomGradleExtensionAPI.class);
        this.runs = this.project.getExtensions().getByType(GlueRunsExtension.class);
    }

    @Test
    void eachSideRunsInAFolderOfItsOwn() {
        for (String side : List.of("client", "server")) {
            assertEquals(this.folder.resolve("run").resolve(side).toFile(),
                    this.run(side).getRunDirectory().get().getAsFile());
        }
    }

    @Test
    void namesLoomsRunsAndGivesThemALaunch() {
        this.loom.getRuns().configureEach(run -> run.getGenerateRunConfig().set(false));

        this.runs.client("Mod", run -> run.getJvmArguments().add("-Dmod.source=web"));

        assertEquals("Mod", this.run("client").getDisplayName().get());
        assertEquals(List.of("-Dmod.source=web"), this.run("client").getJvmArguments().get());
        assertTrue(this.run("client").getGenerateRunConfig().get());
        assertFalse(this.run("server").getGenerateRunConfig().get(), "a side the block does not name stays as Loom made it");
    }

    @Test
    void aRenderProfileIsTheClientWhateverIsSaidOfItLater() {
        File shared = this.folder.resolve("shared").toFile();
        this.runs.renderProfiles();
        this.runs.clientTests();
        this.runs.client("Mod", run -> {
            run.getSourceSet().set("gametest");
            run.getRunDirectory().set(shared);
        });

        for (String profile : List.of("clientSodium", "clientIris")) {
            assertEquals(shared, this.run(profile).getRunDirectory().get().getAsFile());
        }
        assertEquals("Mod (Sodium)", this.run("clientSodium").getDisplayName().get());
        assertEquals("Mod (Iris)", this.run("clientIris").getDisplayName().get());
        this.forgetTheDependencies();
        Set<File> testMod = this.sourceSet("gametest").getOutput().getFiles();
        assertTrue(this.sourceSet("sodium").getRuntimeClasspath().getFiles().containsAll(testMod));
        assertTrue(this.sourceSet("iris").getRuntimeClasspath().getFiles().containsAll(testMod));
    }

    @Test
    void irisRunsOnSodiumAndWithoutTheOldLoggingApi() {
        this.runs.renderProfiles();
        ModuleDependency preprocessor = this.project.getConfigurations().getByName("irisRuntimeOnly").getDependencies()
                .withType(ModuleDependency.class).matching(dependency -> dependency.getName().equals("jcpp"))
                .iterator().next();
        this.forgetTheDependencies();
        File sodium = this.folder.resolve("sodium.jar").toFile();
        this.project.getDependencies().add("sodiumRuntimeOnly", this.project.files(sodium));

        assertTrue(this.sourceSet("iris").getRuntimeClasspath().contains(sodium));
        assertEquals(List.of("org.slf4j"), preprocessor.getExcludeRules().stream().map(ExcludeRule::getGroup).toList());
    }

    @Test
    void theOrderOfTestsAndProfilesDoesNotMatter() {
        this.runs.clientTests();
        this.runs.renderProfiles();

        assertTrue(this.project.getTasks().getNames()
                .containsAll(List.of("listClientTests", "clientTest", "clientTestSodium", "clientTestIris")));
    }

    @Test
    void withoutProfilesThereIsOneTestTask() {
        this.runs.clientTests();

        assertEquals(Set.of("clientTest"), Set.copyOf(this.project.getTasks().getNames().stream()
                .filter(name -> name.startsWith("clientTest")).toList()));
    }

    @Test
    void theTestModComesFromTheJarOfTheLaunchAlone() {
        this.runs.client("Mod", run -> run.getSourceSet().set("gametest"));
        this.runs.renderProfiles();
        this.runs.clientTests();

        this.forgetTheDependencies();
        Set<File> testMod = this.sourceSet("gametest").getOutput().getFiles();
        for (String name : List.of("clientTest", "clientTestSodium", "clientTestIris")) {
            Set<File> classpath = this.tests(name).getClasspath().getFiles();
            assertTrue(classpath.stream().noneMatch(testMod::contains), name);
            assertTrue(classpath.contains(new File(this.folder.toFile(), "build/client-test-mods/" + name + ".jar")), name);
        }
    }

    @Test
    void aLaunchHasTenMinutesUnlessTheModSaysOtherwise() {
        this.runs.clientTests();

        assertEquals(Duration.ofMinutes(10), this.tests("clientTest").getTimeout().get());
    }

    @Test
    void theTimeoutHoldsForEveryProfile() {
        this.runs.renderProfiles();
        this.runs.clientTests(tests -> tests.getTimeout().set(Duration.ofMinutes(45)));

        assertEquals(Duration.ofMinutes(45), this.tests("clientTestIris").getTimeout().get());
    }

    /** Loom needs the game to write a launch: here a file stands for one, among what its task says it writes. */
    @Test
    void afterLoomEachProjectMovesItsLaunchesToTheFolderOfTheRoot() throws IOException {
        Project editor = this.child("editor");
        Project engine = this.child("engine");
        ProjectBuilder.builder().withName("plain").withParent(this.project).build();
        new LaunchFolder(this.folder.toFile()).replace(":plain", List.of(this.launch("plain")));

        for (Project imported : List.of(this.project, editor, engine, this.project)) this.importInIntelliJ(imported);

        assertEquals(Set.of("mod.run.xml", "editor.run.xml", "engine.run.xml"), this.launches());
    }

    /** Its files are gone each time: up to date, it would write none, and the next import would fail. */
    @Test
    void gradleNeverTakesTheLaunchesOfLoomForUpToDate() {
        TaskInternal loom = (TaskInternal) this.project.getTasks().getByName("ideaSyncTask");

        assertTrue(loom.getReasonNotToTrackState().isPresent());
    }

    @Test
    void refusesATestModWithoutAnId() throws IOException {
        Files.writeString(this.folder.resolve("src/test/e2e/resources/fabric.mod.json"), "{ \"schemaVersion\": 1 }");

        GradleException refusal = assertThrows(GradleException.class, () -> this.runs.clientTests());

        assertTrue(refusal.getMessage().startsWith("The test mod has no id"), refusal.getMessage());
    }

    @Test
    void refusesAProjectWithoutLoom() {
        Project bare = ProjectBuilder.builder().withProjectDir(this.folder.toFile())
                .withGradleUserHomeDir(GRADLE_HOME).build();

        Exception refusal = assertThrows(Exception.class, () -> bare.getPluginManager().apply(GlueRunsPlugin.class));

        assertEquals("Apply Fabric Loom before fr.lacaleche.glue.runs", refusal.getCause().getMessage());
    }

    private Project child(String name) {
        Project child = ProjectBuilder.builder().withName(name).withParent(this.project)
                .withProjectDir(this.folder.resolve(name).toFile()).build();
        child.getPluginManager().apply("net.fabricmc.fabric-loom");
        child.getPluginManager().apply(GlueRunsPlugin.class);
        return child;
    }

    private void importInIntelliJ(Project project) throws IOException {
        project.getExtensions().getByType(LoomGradleExtensionAPI.class).getRuns()
                .configureEach(run -> run.getGenerateRunConfig().set(false));
        Task loom = project.getTasks().getByName("ideaSyncTask");
        loom.getOutputs().file(this.launch(project == this.project ? "mod" : project.getName()));
        for (Task next : loom.getFinalizedBy().getDependencies(loom)) {
            next.getActions().forEach(action -> action.execute(next));
        }
    }

    private File launch(String name) throws IOException {
        Path launches = Files.createDirectories(this.folder.resolve(".idea/runConfigurations"));
        return Files.writeString(launches.resolve(name + ".xml"), "").toFile();
    }

    private Set<String> launches() {
        return Stream.of(this.folder.resolve(".run").toFile().list()).filter(name -> name.endsWith(".run.xml"))
                .collect(Collectors.toSet());
    }

    private RunConfigSettings run(String name) {
        return this.loom.getRuns().getByName(name);
    }

    private SourceSet sourceSet(String name) {
        return this.project.getExtensions().getByType(SourceSetContainer.class).getByName(name);
    }

    private RunClientTests tests(String name) {
        return (RunClientTests) this.project.getTasks().getByName(name);
    }

    /** So that a classpath is read without a repository. */
    private void forgetTheDependencies() {
        this.project.getConfigurations().forEach(configuration -> configuration.getDependencies().clear());
    }

    /** A catalog that knows every library: a built project has no version catalog in a unit test. */
    private static VersionCatalogsExtension catalogs(Project project) {
        ClassLoader loader = GlueRunsPluginTest.class.getClassLoader();
        Object catalog = Proxy.newProxyInstance(loader, new Class<?>[]{VersionCatalog.class}, (proxy, method, arguments) ->
                Optional.of(project.provider(() -> project.getDependencyFactory().create("mods:" + arguments[0] + ":1"))));
        return (VersionCatalogsExtension) Proxy.newProxyInstance(loader, new Class<?>[]{VersionCatalogsExtension.class},
                (proxy, method, arguments) -> method.getReturnType() == Optional.class ? Optional.of(catalog) : catalog);
    }
}
