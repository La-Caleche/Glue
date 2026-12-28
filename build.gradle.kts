plugins {
    id("net.fabricmc.fabric-loom")
    id("fr.lacaleche.caldle")
}

// Everything identical across the library and its development modules lives here; build files
// declare only what is genuinely project-specific (extra dependencies, access wideners, run configs).
allprojects {
    apply(plugin = "net.fabricmc.fabric-loom")
    apply(plugin = "fr.lacaleche.caldle")

    repositories {
        maven("https://api.modrinth.com/maven")
    }

    val libs = rootProject.extensions.getByType<VersionCatalogsExtension>().named("libs")

    dependencies {
        "minecraft"(libs.findLibrary("minecraft").get())
        "implementation"(libs.findLibrary("fabric-loader").get())
        "implementation"(libs.findLibrary("fabric-api").get())
        "testImplementation"(libs.findLibrary("junit-jupiter").get())
        "testRuntimeOnly"(libs.findLibrary("junit-platform-launcher").get())
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    tasks.named<ProcessResources>("processResources") {
        inputs.property("version", project.version)
        filesMatching("fabric.mod.json") {
            expand("version" to project.version)
        }
    }

    tasks.named<Jar>("jar").configure {
        archiveBaseName.set(project.name)
        destinationDirectory.set(rootDir.resolve("build").resolve("libs"))
    }
}

// The library itself: `src/main` runs on both sides, `src/client` only on the client.
loom {
    splitEnvironmentSourceSets()

    mods {
        register("glue") {
            sourceSet(sourceSets.main.get())
            sourceSet(sourceSets.getByName("client"))
        }
    }

    accessWidenerPath = file("src/main/resources/glue.accesswidener")

    // The showcase is the runnable project.
    runs {
        remove(getByName("client"))
        remove(getByName("server"))
    }
}

val client = sourceSets.getByName("client")

dependencies {
    "clientCompileOnly"(libs.iris)
    "clientCompileOnly"(libs.sodium)
    testRuntimeOnly(libs.sodium)

    // Native OS file dialogs. Declared on main so the published POM, the jar's single dependency
    // list, carries them. Minecraft ships LWJGL without NFD, so the player jar nests the binding and
    // its natives for every platform the game runs on.
    implementation(libs.lwjgl.nfd)
    include(libs.lwjgl.nfd)
    val nfdVersion = libs.versions.lwjgl.nfd.get()
    listOf("windows", "linux", "macos", "macos-arm64").forEach { platform ->
        val natives = "org.lwjgl:lwjgl-nfd:$nfdVersion:natives-$platform"
        runtimeOnly(natives)
        include(natives)
    }
}

// Client tests exercise rendering, viewport and file-dialog code without starting Minecraft.
sourceSets.test {
    compileClasspath += client.output + client.compileClasspath
    runtimeClasspath += client.output + client.runtimeClasspath
}

// The published artifacts: the library and the client test helpers.
tasks.register("libraryJars") {
    group = "build"
    description = "Builds the jar of every published project into build/libs/"
    dependsOn(":jar", ":glue-gametest:jar")
}
