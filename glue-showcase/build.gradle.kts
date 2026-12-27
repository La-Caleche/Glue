plugins {
    id("net.fabricmc.fabric-loom")
    id("fr.lacaleche.caldle")
}

dependencies {
    // The whole jar: by default Gradle compiles against the classes of Glue's `main` alone, without the client's.
    implementation(project(":")) {
        attributes {
            attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        }
    }

    compileOnly(libs.iris)
}

loom {
    runs {
        named("client") {
            client()
            configName = "Glue Showcase"
            ideConfigGenerated(true)
            runDir("../../.run/client-26.3")
        }

        named("server") {
            server()
            configName = "Glue Showcase Server"
            ideConfigGenerated(true)
            runDir("../../.run/server-26.3")
        }
    }
}

fabricApi {
    // Writes src/main/generated, which joins the resources; the block shapes come from here.
    configureDataGeneration {
        modId.set("glue-showcase")
    }

    configureTests {
        createSourceSet.set(true)
        modId.set("glue-showcase-tests")
        enableGameTests.set(false)
        // The shared convention supplies per-profile tasks with native --tests options.
        enableClientGameTests.set(false)
    }
}

sourceSets.named("gametest") {
    java.setSrcDirs(listOf("src/test/e2e/java"))
    resources.setSrcDirs(listOf("src/test/e2e/resources"))
}

dependencies {
    "gametestImplementation"(project(":glue-gametest"))
    "gametestAnnotationProcessor"(project(":glue-gametest"))
}

apply(from = rootProject.file("gradle/render-profiles.gradle.kts"))
apply(from = rootProject.file("gradle/client-tests.gradle.kts"))
