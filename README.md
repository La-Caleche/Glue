# Glue

Glue is a modular Fabric library for Minecraft 26.3 and Java 25. It
provides typed registries, rendering pipelines and post effects, native dialogs, and Fabric client
GameTest helpers. Colored dynamic lighting lives in [Lumos](https://gitlab.lacaleche.cc/loccamy/java/lumos),
a separate mod built on Glue; Chromium web interfaces live in [Porthole](https://gitlab.lacaleche.cc/loccamy/java/porthole), which does not
depend on Glue.

- [Documentation](https://gitlab.lacaleche.cc/loccamy/java/glue-docs), maintained in the separate `glue-docs` repository
- [Getting started](https://gitlab.lacaleche.cc/loccamy/java/glue-docs/-/blob/main/src/content/docs/getting-started.md)
- [Showcase](glue-showcase/README.md)

## Projects

| Artifact | Fabric mod id | Environment | Provides |
|---|---|---|---|
| `glue` | `glue` | both | Registries, packets/codecs, data components, math, shapes and history; on the client, pipelines, post effects, materials, outlines, scenes, compatibility and native dialogs. |
| `glue-gametest` | `glue-gametest` | client, development | Fabric client GameTest helpers: UI input, assertions, async waits and Iris. |
| `glue-showcase` | `glue-showcase` | both, development | Runnable demos and integration scenarios. |
| `glue-runs-gradle` | none, a Gradle plugin | development | `fr.lacaleche.glue.runs`: a mod's client, server, Sodium and Iris profiles, and client tests. |

Glue is one mod, built from the repository root. `src/main` holds what runs on both sides and
`src/client` what runs only on the client; Loom marks the client entries in the jar, so a dedicated
server never loads them. `glue`, `glue-gametest` and the Gradle plugin are published. `glue-showcase` is built as a
development artifact but is not published by release CI. Fabric API is required; Iris and Sodium
integrations are optional and runtime-guarded. Packages named `internal` are not supported API.

## What a player installs

One file, `glue-<version>.jar`, on the client and on a dedicated server alike.
`glue-gametest-<version>.jar` is for development only; never ship it.

## Use Glue

Artifacts are hosted on the private La Calèche Reposilite. Add the repository to the consumer's
`build.gradle.kts` (or under `dependencyResolutionManagement.repositories` in
`settings.gradle.kts`):

```kotlin
repositories {
    maven {
        name = "La Calèche Private"
        url = uri("https://reposilite.lacaleche.cc/private")
        credentials {
            username = providers.gradleProperty("lc.reposilite.readonly.name").get()
            password = providers.gradleProperty("lc.reposilite.readonly.token").get()
        }
    }
}
```

Then add Glue:

```kotlin
dependencies {
    implementation("fr.lacaleche.glue:glue:<version>")
}
```

Declare the `glue` mod id in `fabric.mod.json`. See
[Getting Started](https://gitlab.lacaleche.cc/loccamy/java/glue-docs/-/blob/main/src/content/docs/getting-started.md) for dependency relationships and setup.

`glue-gametest` is a development dependency. Put it in a dedicated testmod or development source
set, never in the dependency graph or descriptor of a released mod.
Its [Fabric client-test helpers](glue-gametest/README.md) provide sequential UI scenarios under
the showcase's `src/test/e2e`, discovered automatically and runnable with
`:glue-showcase:clientTest`. `:glue-showcase:listClientTests` lists them without launching Minecraft.
The plugin `fr.lacaleche.glue.runs` [sets them up](glue-gametest/README.md#build-integration).

## Build

The repository requires JDK 25 and read access to the private Maven repository. Credentials can come
from `REPOSILITE_TOKEN_NAME` / `REPOSILITE_TOKEN_SECRET`, or from
`lc.reposilite.readonly.name` / `lc.reposilite.readonly.token` in
`~/.gradle/gradle.properties`.

```shell
./gradlew compileJava test
./gradlew libraryJars
./gradlew jar
```

<details>
<summary>PowerShell</summary>

```powershell
.\gradlew.bat compileJava test
.\gradlew.bat libraryJars
.\gradlew.bat jar
```

</details>

- `libraryJars` writes the `glue` and `glue-gametest` jars to `build/libs/`.
- `jar` also builds the showcase jar.
- `check` runs unit tests and static analysis; CI also builds the jars. Live client tests
  are explicit `clientTest` tasks.

## Run the Showcase

```shell
./gradlew :glue-showcase:runClient
./gradlew :glue-showcase:runServer
```

<details>
<summary>PowerShell</summary>

```powershell
.\gradlew.bat :glue-showcase:runClient
.\gradlew.bat :glue-showcase:runServer
```

</details>

The client and the dedicated server run in `client-<minecraft>` and `server-<minecraft>` of the folder that the Gradle
property `lc.occamy.runs` names, and in `run/client` and `run/server` without it. Launch profiles and client-test
commands are documented in the [showcase README](glue-showcase/README.md). The first server launch
stops for the Minecraft EULA; set `eula=true` in that profile's `eula.txt` before restarting it.
Use `runClientSodium` or `runClientIris` for the optional rendering integrations, and
`clientTestSodium` or `clientTestIris --tests <scenario>` for their isolated tests. Assets under
`glue-showcase/src/test/assets` are copied automatically into each test profile.

## Release

`app.version` in `gradle.properties` is the release version. A pushed tag triggers CI publication of
`glue`, `glue-gametest` and the Gradle plugin and stores the showcase jar as an artifact. Before tagging, verify
that the tag name exactly matches `app.version`; use an annotated, unprefixed tag to match existing
releases. Tag `glue-docs` with the same version to publish the matching documentation.
