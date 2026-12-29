plugins {
    id("net.fabricmc.fabric-loom")
    id("fr.lacaleche.caldle")
    id("fr.lacaleche.glue.runs")
}

glueRuns {
    client("Glue Showcase")
    server("Glue Showcase Server")
    renderProfiles()
    clientTests()
}

// The plugin asks for the published glue-gametest; here it is the project beside.
configurations.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("fr.lacaleche.glue:glue-gametest")).using(project(":glue-gametest"))
    }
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

fabricApi {
    // Writes src/main/generated, which joins the resources; the block shapes come from here.
    configureDataGeneration {
        modId.set("glue-showcase")
    }
}
