import java.util.Properties

plugins {
    `java-gradle-plugin`
    `maven-publish`
}

// An included build reads neither the properties nor the catalog of the build that includes it.
val glue = Properties().apply { file("../gradle.properties").inputStream().use { load(it) } }
val loom = "net.fabricmc:fabric-loom:${glue["loomVersion"]}"

group = "fr.lacaleche.glue"
version = providers.gradleProperty("app.version").getOrElse(glue.getProperty("app.version"))

java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}

gradlePlugin {
    plugins {
        create("glueRuns") {
            id = "fr.lacaleche.glue.runs"
            implementationClass = "fr.lacaleche.glue.runs.gradle.GlueRunsPlugin"
            displayName = "Glue runs"
            description = "The runs of the game a mod declares: its client, its server, Sodium and Iris, and its client tests"
        }
    }
}

repositories {
    maven("https://maven.fabricmc.net/")
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    // The mod's own Loom: the plugin must see the same classes as its build.
    compileOnly(loom)
    testImplementation(loom)
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("**/version.properties") { expand("version" to version) }
}

tasks.test {
    useJUnitPlatform()
}

publishing {
    repositories {
        maven {
            name = "reposilite-private"
            url = uri("https://reposilite.lacaleche.cc/private")
            credentials {
                username = System.getenv("REPOSILITE_TOKEN_NAME")
                password = System.getenv("REPOSILITE_TOKEN_SECRET")
            }
            authentication { create<BasicAuthentication>("basic") }
        }
    }
}
