# Glue client GameTest helpers

`glue-gametest` provides sequential helpers for **Fabric Client GameTest** on Minecraft 26.3.
Tests implement `FabricClientGameTest`; Fabric owns discovery, the test thread, ticks, client/server
dispatch, worlds and screenshots. Glue adds compile-time test discovery, input-driven container
interactions, retrying assertions, asynchronous waits and scoped Iris toggles. The module is a development dependency,
with no dependency on Glue itself.

## Write a test

The runnable example is
[`InventoryClientTest`](../glue-showcase/src/test/e2e/java/fr/lacaleche/glue/testmod/gametest/InventoryClientTest.java).
After preparing a survival player with three diamonds in hotbar slot zero, its interaction is:

```java
ClientTest game = new ClientTest(context);
ContainerTest inventory = game.openInventory();

inventory.playerSlot(0).expectItem(Items.DIAMOND, 3);
inventory.playerSlot(0).click();
inventory.playerSlot(0).expectEmpty();
inventory.expectCarried(Items.DIAMOND, 3);
context.takeScreenshot("inventory-picked-up");

inventory.playerSlot(1).rightClick();
inventory.playerSlot(1).expectItem(Items.DIAMOND, 1);
inventory.expectCarried(Items.DIAMOND, 2);
inventory.playerSlot(1).click();
inventory.expectCarriedEmpty();
inventory.close();
```

These calls execute in order. `openInventory()` presses the configured inventory key;
`click()` and `rightClick()` move the cursor and use Fabric's mouse input. They do not call a
menu's mutation methods directly. Fabric injects events into Minecraft's input handlers, rather
than into the operating system.

### Assertions and lifecycle

- Call the helpers on Fabric's gametest thread, inside `runTest(ClientGameTestContext)`.
- Create a world with `try (TestSingleplayerContext world = context.worldBuilder().create())`.
  The world closes on success or assertion failure. Fabric requires the test to return to the title
  screen; it does not reset every static state held by mods.
- Use `world.getServer().runOnServer(...)` for fixture setup and server assertions. A client-side
  expectation checks client state; verify authoritative server state separately when it matters.
- `new ClientTest(context).expect(description, assertion)` retries `AssertionError` on the client
  thread while Fabric advances ticks. The timeout overload accepts a positive tick budget;
  the default is Fabric's 200 ticks. The failure retains the last assertion as its cause.
- Assertion callbacks must be short, read-only checks. Runtime exceptions and stale handles fail
  immediately. Never block a game-thread callback waiting for another tick or future.
- `playerSlot(0..8)` addresses hotbar slots, `playerSlot(9..35)` the main inventory.
  `slot(index)` instead addresses the container menu's index, including crafting and armor slots.
- Stack expectations compare item and exact count, not components. Use `expect` for custom checks.
- Container handles belong to one screen instance. They survive layout/GUI-scale changes but reject
  operations after the screen closes or is replaced. Click coordinates use the current container
  origin and window units, including the recipe-book offset.
- `openInventory()` expects gameplay and a non-creative player. For an already-open container, use
  `game.container(YourContainerScreen.class)`.

Screenshots remain Fabric's `context.takeScreenshot(...)` and `assertScreenshotEquals(...)` APIs.
A saved screenshot is an artifact, not a visual assertion. Fabric can generate absent comparison
templates when `fabric.client.gametest.testModResourcesPath` is configured; CI requiring strict
golden-image validation must not silently generate missing references.

## Asynchronous work and rendering

`game.await(description, future, Duration)` waits for an external operation while Fabric keeps
advancing the game. Create client-owned futures through `context.computeOnClient(...)`; never
`join()` one on the render thread. The deadline uses wall-clock time, and exceptions retain their
original runtime/error cause. The producer retains ownership of the future, including cancellation.
`game.waitUntil(description, predicate, Duration)` is the corresponding wall-clock condition wait.

`game.waitForWorldFrames(count)` observes actual world renders through one lazily installed Fabric
render event. It is useful after synchronous resource reloads, where catch-up ticks alone do not
prove that a new frame has rendered. A loaded world is required.

```java
try (IrisTest iris = new IrisTest(context)) {
    iris.setEnabled(false);
    context.takeScreenshot("without-shaders");
    iris.setEnabled(true);
    context.takeScreenshot("with-shaders");
}
```

Iris remains optional until `IrisTest` is used. It turns Iris's own switch, the one a player uses:
the shaders can be turned off even when no shaderpack loads, while turning them on then fails. A
changed state waits for ten world frames. Close this scope before closing the world so the switch
can be put back as it was and a frame rendered.

## Film camera moves

`FilmRecorder` films scripted camera moves straight to a video, with no one at the keyboard. Film
time drives the game: before each frame the recorder ticks the game up to that frame's moment,
renders it with a fixed partial tick and pipes it to ffmpeg. The film is therefore the same on any
machine, and recording runs at real time or slower.

```java
Vec3 center = context.computeOnClient(client -> client.player.position());
CameraPath orbit = CameraPath.orbit(center, 12, 6, 0, 180, 70, 3);
CameraPath film = orbit.then(CameraPath.move(orbit.at(3), CameraPose.lookingAt(center.add(0, 30, -4), center, 70), 2));
try (FilmRecorder recorder = FilmRecorder.start(context, Path.of("films", "orbit.mp4"), 1920, 1080, 30)) {
    recorder.aim(film.at(0));
    world.getConnection().waitForChunksRender();
    recorder.record(film);
}
```

`CameraPose` uses Minecraft's conventions: yaw 0 looks south (+Z), and positive pitch looks down.
`CameraPath` offers `hold`, `move` (eased), `track` (eased, always facing a target) and `orbit`
(constant speed); `then` chains them. A relative output path resolves against the game directory.
Its extension picks the container: `mp4`, `mov` and `mkv` hold H.264, and `avi` holds MJPEG.
ffmpeg must be on the `PATH` or named by `-Dglue.film.ffmpeg`; its messages go to `<output>.log`.

The camera moves on its own while the player stays put and unrendered. Keep the player near the
filmed area so its chunks load. `aim` points the camera without filming, so the first shot's sections
can compile before recording starts. Code that animates a scene can follow `recorder.seconds()`
instead of the wall clock; `Minecraft.getDeltaTracker()` returns the frame's fixed step. While
recording, the window takes the film's size, the HUD and hand are hidden, view bobbing is off and
chunk sections do not fade in. `close()` finishes the file and restores them all.

## Run the showcase tests

```powershell
.\gradlew.bat :glue-showcase:listClientTests
.\gradlew.bat :glue-showcase:clientTest
.\gradlew.bat :glue-showcase:clientTest --tests inventory --tests scenes
```

Each task creates a fresh profile under `glue-showcase/build/run/<task-name>`, runs the
selected Fabric client tests, and exits. Screenshots go into that profile's `screenshots/` directory.
The profile is cleared before each run. The game process has a ten-minute Gradle task timeout,
in addition to the per-assertion tick timeouts. A timeout based on ticks alone cannot stop a frozen
render or server thread.

Without a selector, all automatically runnable tests are selected. Tests marked
`@ClientTestSpec(explicitOnly = true)` are listed but require explicit selection. The inventory
scenario checks pickup, deposit, synchronization, layout changes and stale handles; the default
suite also includes the scene and viewport scenarios.

Optional-mod variants have named tasks:

```powershell
.\gradlew.bat :glue-showcase:clientTestSodium --tests inventory
.\gradlew.bat :glue-showcase:clientTestIris --tests viewport-sky
```

`clientTest` has neither Iris nor Sodium. The other tasks add only their declared rendering stack.
All three copy `src/test/assets/` into the isolated game directory before launch. Shader fixtures
live under `assets/shaderpacks/` and are selected by `assets/config/iris.properties`, just like a
normal game profile. See the [asset guide](../glue-showcase/src/test/assets/README.md) and
[scenario catalogue](../glue-showcase/README.md#fabric-client-tests).

## Automatic discovery

The test mod is the `gametest` source set, in `src/test/e2e/java` and `src/test/e2e/resources`. **Adding a public concrete implementation
of `FabricClientGameTest` is enough.** No registry or JSON entry needs to be maintained. Inheritance
from a fixture and public static nested classes are supported. Fabric needs a public no-argument
constructor; invalid implementations are diagnosed at compilation.

Default short names are kebab-case, stripping a final `ClientTest`, `GameTest` or `Test`:
`InventoryClientTest` becomes `inventory`, and nested `ViewportSky` becomes `viewport-sky`.
An optional `@ClientTestSpec("scenes")` keeps a custom short name next to its class.
Short names use lowercase letters/digits and `_.:-`; `auto` and `all` are reserved selectors.

For tests with external prerequisites, use metadata on the concrete class:

```java
@ClientTestSpec(explicitOnly = true)
```

The annotation is optional and is not inherited from fixtures or enclosing types. Human-assisted
tests in the showcase use `explicitOnly`; ordinary tests need no annotation. The
[native-dialog class](../glue-showcase/src/test/e2e/java/fr/lacaleche/glue/testmod/gametest/NativeDialogsClientTest.java)
shows the complete example.

### Selection

- `listClientTests` compiles and lists every discovered test, with `[explicit]` and its binary class
  name where applicable, without starting Minecraft.
- No option, or `--tests auto`, selects all tests not marked `explicitOnly`.
- Repeat `--tests` or separate selectors with commas. They accept a short name, a simple class name, a full binary class name,
  or `*` wildcards. For example, `inventory,scenes` or `*IrisHud`.
- `all` or `*` explicitly includes every test, including shader, network and manual tests.
- Exact ambiguous short names fail with the candidate classes; a fully qualified name disambiguates.
  A selector matching nothing, an empty selector or an empty discovered suite fails before launch.
- Selection is deterministic; repeated matches run only once. Metadata indexes are regenerated when
  sources are changed, renamed or removed.

Fabric's generated test-mod descriptor contains only the selected classes. `--tests` is a native
Gradle task option selecting these Fabric entrypoints, not Jupiter methods. The task subclasses
Loom's `RunGameTask`, so Minecraft launch arguments, natives and platform handling still belong to
Loom. Test outputs do not enter showcase or library jars. Ordinary JUnit tests still run with `test`.

### Build integration

The Gradle plugin `fr.lacaleche.glue.runs`, published with Glue and at its version, declares every run
of a mod. Its block comes after `loom {}` and before `dependencies {}`; the order inside it is free:

```kotlin
import java.time.Duration

plugins {
    id("net.fabricmc.fabric-loom")
    id("fr.lacaleche.glue.runs") version "<version>"
}

glueRuns {
    client("My Mod")
    server("My Mod Server")
    renderProfiles()
    clientTests { timeout = Duration.ofMinutes(45) }
}
```

| Written | Does |
|---|---|
| the plugin alone | Loom's `client` and `server` run in `client-<minecraft>` and `server-<minecraft>` of the folder the Gradle property `lc.occamy.runs` names, or in `run/client` and `run/server` of the root project without it. |
| `client(name) {}`, `server(name) {}` | Names Loom's run and gives it a launch in the IDE. The braces configure Loom's own run: `sourceSet = "gametest"` loads the test mod in the client. |
| `renderProfiles()` | `runClientSodium`, and `runClientIris` on top of it: the same client with the `sodium` and `iris` libraries of `gradle/libs.versions.toml`. |
| `clientTests {}` | The test mod, with `glue-gametest` and its annotation processor, then `listClientTests`, `clientTest` and one more task per render profile. A launch is stopped after `timeout`, ten minutes by default. `-Ptracy` streams it to a Tracy viewer. |

IntelliJ gets the launches at each import of the Gradle project, in the folder `.run/` of the root project. It reads
them there when the mod is opened alone, and when it is linked in another project. That folder keeps itself out of git.
The plugin writes its launches again at each import, and takes away those whose run is gone: to change one, copy it
under another name. A launch you made there yourself stays.

The processor writes `META-INF/glue/client-tests.tsv` beside the compiled tests. A task reads it, applies
the selection and writes its own test-mod jar under `build/client-test-mods/`, whose descriptor names
the selected tests in `fabric-client-gametest`, whatever the source one holds there. Compiled resources
are never rewritten per selection. Each task empties its game folder, copies `src/test/assets` into it when the mod has
one, and replaces the test source-set roots on its runtime classpath with its own jar,
which contains the selected entrypoints and test resources, but not the game-profile assets. Fabric
remains the only test executor.

Discovery uses javac's type model, not reflection or a runtime classpath scan. It never instantiates
tests or bootstraps Minecraft. The processor is deliberately non-incremental because it indexes
unannotated source types too: each compilation reconstructs the complete index. Only classes in
that Java compilation are candidates; dependency classes are used to resolve inheritance, not
automatically added to the suite.

## Migration from the step runner

The previous step DSL, runtime registries, client entrypoint and report-text runner have been
removed. Tests now implement Fabric's interface and use ordinary Java control flow and
try-with-resources. The showcase's twelve previous scenarios live under `src/test/e2e` alongside
the inventory example. Main mod initialization no longer registers tests or requires this module.

The showcase's `WorldClientTest` is a shared disposable-world fixture, with a failure capture and
screen cleanup. There is no parallel execution engine or string-based tool registry.

Rendering tests build a reproducible arena instead of modifying an existing world. The Lumos
scenarios left with Lumos for its own repository, and the web scenarios with
[Porthole](https://gitlab.lacaleche.cc/minecraft/mods/porthole); both run on these helpers.

### Verification notes

The inventory, scenes, bundles, startup indicator, full web and viewport scenarios have passed in
a real Windows client without Iris/Sodium. The five shader scenarios, since moved to Lumos, had also passed with
Complementary Unbound 5.7.1 + Euphoria Patches 1.8.6, exercising actual shader toggles and rendered
frame waits. Captures are diagnostic evidence; these scenarios do not claim pixel-golden validation.

The external-site scenario also passed navigation, input and capture on La Calèche, Google and
YouTube; Google returned a challenge page, so search-result content was not validated. The native-dialog
scenario requires a human to cancel OS dialogs and was not exercised during this migration. A previous deliberately failing
inventory test propagated its assertion into a Gradle failure, but ended with Windows native status
`0xC0000409` during JCEF shutdown; that failure-shutdown path still needs dedicated investigation.

The public site, [docs.lacaleche.cc](https://docs.lacaleche.cc), is maintained in `la-caleche/docs`; its matching page needs a
separate update.
