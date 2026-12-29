package fr.lacaleche.glue.runs.gradle;

import net.fabricmc.loom.api.LoomGradleExtensionAPI;
import net.fabricmc.loom.configuration.ide.RunConfigSettings;
import org.gradle.api.Action;
import org.gradle.api.DomainObjectSet;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.artifacts.ExternalModuleDependency;
import org.gradle.api.artifacts.VersionCatalog;
import org.gradle.api.artifacts.VersionCatalogsExtension;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.file.FileCollection;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;

import javax.inject.Inject;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

/**
 * The {@code glueRuns} block. It comes after {@code loom {}}, whose split source sets the client tests see, and before
 * {@code dependencies {}}, since {@link #clientTests} creates configurations a mod may add to. The order of the calls
 * inside the block does not matter.
 */
public abstract class GlueRunsExtension {

    private final Project project;
    private final LoomGradleExtensionAPI loom;
    private final SourceSetContainer sources;
    /** Live: what {@link #clientTests} does with each also happens to those declared after it. */
    private final DomainObjectSet<SourceSet> profiles;

    @Inject
    public GlueRunsExtension(Project project, LoomGradleExtensionAPI loom) {
        this.project = project;
        this.loom = loom;
        this.sources = project.getExtensions().getByType(SourceSetContainer.class);
        this.profiles = project.getObjects().domainObjectSet(SourceSet.class);
    }

    public void client(String name) {
        this.client(name, run -> { });
    }

    /** Names Loom's client and gives it a launch in the IDE. The block configures Loom's own run. */
    public void client(String name, Action<? super RunConfigSettings> action) {
        this.declare("client", name, action);
    }

    public void server(String name) {
        this.server(name, run -> { });
    }

    /** Names Loom's server and gives it a launch in the IDE. The block configures Loom's own run. */
    public void server(String name, Action<? super RunConfigSettings> action) {
        this.declare("server", name, action);
    }

    /**
     * Adds {@code clientSodium}, and {@code clientIris} on top of it: the client as the mod declares it, in the same
     * folder, plus the {@code sodium} and {@code iris} of the mod's catalog.
     */
    public void renderProfiles() {
        RunConfigSettings client = this.loom.getRuns().getByName("client");
        // The block may still name another source set for the client.
        SourceSet sodium = this.createProfile("sodium",
                () -> this.sources.getByName(client.getSourceSet().get()).getRuntimeClasspath());
        SourceSet iris = this.createProfile("iris", sodium::getRuntimeClasspath);
        this.addIrisLibraries(iris.getRuntimeOnlyConfigurationName());

        for (SourceSet profile : List.of(sodium, iris)) {
            String suffix = capitalized(profile.getName());
            this.loom.getRuns().create("client" + suffix, run -> {
                run.inherit(client);
                run.getRunDirectory().set(client.getRunDirectory());
                run.getSourceSet().set(profile.getName());
                run.getDisplayName().set(client.getDisplayName().map(name -> name + " (" + suffix + ")"));
            });
            this.profiles.add(profile);
        }
    }

    public void clientTests() {
        this.clientTests(settings -> { });
    }

    /**
     * Makes {@code src/test/e2e} the test mod, in the {@code gametest} source set with glue-gametest, and adds
     * {@code listClientTests}, {@code clientTest} and a {@code clientTest<Profile>} for each render profile.
     */
    public void clientTests(Action<? super ClientTestSettings> action) {
        ClientTestSettings settings = this.project.getObjects().newInstance(ClientTestSettings.class);
        settings.getTimeout().convention(Duration.ofMinutes(10));
        action.execute(settings);

        TestMod testMod = TestMod.create(this.project, this.loom, settings);
        testMod.registerList();
        testMod.registerLaunch("clientTest", "without optional mods", this.project.files());
        this.profiles.all(profile -> testMod.registerLaunch("clientTest" + capitalized(profile.getName()),
                "with the " + profile.getName() + " profile", profile.getRuntimeClasspath()));
    }

    private void declare(String side, String name, Action<? super RunConfigSettings> action) {
        RunConfigSettings run = this.loom.getRuns().getByName(side);
        run.getDisplayName().set(name);
        run.getGenerateRunConfig().set(true);
        action.execute(run);
    }

    /**
     * A source set without sources, which holds the optional mod {@code name} away from the client that runs without
     * it.
     *
     * @param classpath the classpath the mod is added to, asked for when a run needs it
     */
    private SourceSet createProfile(String name, Callable<FileCollection> classpath) {
        SourceSet profile = this.sources.create(name);
        profile.getJava().setSrcDirs(List.of());
        profile.getResources().setSrcDirs(List.of());
        profile.setRuntimeClasspath(profile.getRuntimeClasspath().plus(this.project.files(classpath)));

        VersionCatalog catalog = this.project.getExtensions().getByType(VersionCatalogsExtension.class).named("libs");
        Provider<?> mod = catalog.findLibrary(name).orElseThrow(() -> new GradleException(
                "renderProfiles() reads '" + name + "' in gradle/libs.versions.toml, which has no such library"));
        this.project.getDependencies().add(profile.getRuntimeOnlyConfigurationName(), mod);
        return profile;
    }

    /** The libraries Iris nests in its jar, at the versions Iris 1.12.3 nests: they follow the catalogs' {@code iris}. */
    private void addIrisLibraries(String configuration) {
        DependencyHandler dependencies = this.project.getDependencies();
        ExternalModuleDependency preprocessor = (ExternalModuleDependency) dependencies.create("org.anarres:jcpp:1.4.14");
        // Its slf4j-api 1.7, loaded before the game's 2.0, would silence every logger.
        preprocessor.exclude(Map.of("group", "org.slf4j"));
        dependencies.add(configuration, preprocessor);
        dependencies.add(configuration, "io.github.douira:glsl-transformer:3.0.0-pre3");
        dependencies.add(configuration, "org.antlr:antlr4-runtime:4.13.1");
    }

    private static String capitalized(String name) {
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }
}
