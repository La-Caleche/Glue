# Glue Showcase

A runnable module (`glue-showcase`) with content and rendering examples. Its content
continues to use the `glue-test` resource namespace to avoid an unrelated asset migration.
Each demo is intentionally small and maps to one library feature so it can be
read as living documentation. Entry points: **`Testmod`** (both sides) registers the
synced content — blocks, items, data components, block entities, creative tab;
**`TestmodClient`** registers every client-only demo in
`onInitializeClient()`. The module runs on both sides: `:glue-showcase:runClient` and
`:glue-showcase:runServer`.

## Launch profiles

| Rendering stack | Interactive client | Client tests |
|---|---|---|
| Vanilla | `runClient` | `clientTest` |
| Sodium | `runClientSodium` | `clientTestSodium` |
| Iris + Sodium | `runClientIris` | `clientTestIris` |

Interactive clients share one folder and the dedicated server has its own, both
[outside the project](../README.md#run-the-showcase) when `lc.occamy.runs` is set. Their options, worlds and shaderpacks are ordinary Minecraft profile files.
Client tests instead own isolated directories under `glue-showcase/build/run/<task-name>`.
The rendering stack is chosen by the task, not a project-wide property. No periodic screenshot job
is installed during normal play: use the showcase commands, F2, or an explicit test scenario.

## Controls

`/showcase` alone opens the showcase menu, a `UiScreen` built with Glue's UI kit. Its Demos pages
open the scene previews and play the post effects; its UI kit pages show
every kit widget and a borrowed texture. The same demos also have client commands:

- `/showcase effects blur` or `grayscale` switches a post effect on or off.
- `/showcase effects chromatic`, `shattered`, or `impact` plays a timed effect built in Java.
- `/showcase effects vortex` or `pulse` plays a timed effect declared in a JSON file.
- `/showcase scene orbit`, `fps`, `gizmo` or `world-gizmo` opens a scene demo after joining a world.

Press **R** by default to open the same menu while playing. Raycast debugging moved to Glue: press
**F8** for the developer menu and open its Raycast page. It compares vanilla, cell and final block
hits, lists the blocks reaching past their cells, and switches an overlay that marks them in the
world over the full 20-block ray. The showcase also adds its own page and a texture to that menu.

## Feature → file index

| Glue feature | Demonstrated by |
|---|---|
| `BlocksRegistry` | `registries/TestBlocks.java` |
| `ItemsRegistry` (block items + custom item) | `registries/TestItems.java` |
| `ItemGroupsRegistry` (creative tab) | `registries/TestItemGroups.java` |
| `BlockEntitiesRegistry` | `registries/TestBlockEntities.java` |
| `BlocksRendererRegistry` (block tint) | `registries/TestBlocksRenderer.java` |
| `DataComponentTypesRegistry` + `TransformationComponent` | `registries/TestDataComponents.java`, `items/TestComponentItem.java` |
| `KeybindingsRegistry` | `registries/TestKeybinds.java` |
| `CoreShaderRegistry` (`GluePipeline`) | `registries/TestShaders.java` |
| `GlueBlock` + data-driven outline | `blocks/demo/TestOutlineBlock.java` (+ `glue/outlines/example.json`) |
| `GlueVoxelShape` | `blocks/demo/TestOutlineBlock.java` |
| `BlockShapeProvider` (shapes generated from models) | `datagen/ShowcaseBlockShapes.java`, `blocks/demo/TestShapeBlock.java`, `blocks/demo/TestChairBlock.java`, `blocks/demo/TestStoveBlock.java` |
| `IHaveBigOutline` (oversized selection box) | `TestOutlineBlock`, `TestShaderBlock`, `TestSpinningBlock` |
| `GlueTransformStack` (fluent transforms) | `render/block/entity/TestOutlineBlockEntityRenderer.java` (basic), `TestSpinningBlockEntityRenderer.java` (advanced `then()`) |
| `GluePipeline.wrap(collector)` (a vanilla item through a shader) | `TestShaderBlockEntityRenderer.java`, `TestSpinningBlockEntityRenderer.java` |
| `GluePipeline` + `ShadedBufferSource` (geometry over the finished world) | `TestAdditiveSpriteBlockEntityRenderer.java` |
| `Bloom` (halo around emitted light) | `TestAdditiveSpriteBlockEntityRenderer.java` |
| Data-driven `GluePipeline` loading | `AdditiveSpriteRenderer.java` (+ `glue/pipelines/*.json`) |
| Cycling all registered pipelines | `render/TestShaderPipelines.java` (used by the shader block) |
| `PostEffects`, `TimedPostEffect` and `TimedEffectRegistry` | `render/ShowcasePostEffects.java` (+ `glue/timed_effects/*.json`) |
| `BlockSceneRenderer` and `OrbitCameraController` | `scene/BlockSceneTestScreen.java` |
| `FpsCameraController`, mouse capture and entity previews | `scene/FpsViewportTestScreen.java` |
| Block picking, a `Gizmo` in a preview and undo/redo | `scene/GizmoTestScreen.java`, `SceneTestController.java`, `UpdateBlockCommand.java` |
| A `Gizmo` in the world beside a `UiPanelScreen` | `scene/WorldGizmoDemo.java` |

## Scene demos

Join a world, then open them from the Scenes page of `/showcase`, or run `/showcase scene orbit`,
`/showcase scene fps`, `/showcase scene gizmo` or `/showcase scene world-gizmo`. The first three use `AbstractViewportScreen` directly, with
native rendering and input, and each has a panel of UI kit rows at the top right (`ScenePanel`) for
what its shortcuts also do. Each samples nearby
terrain into an owned render target; moving the preview camera or transforming a preview block does
not change the world or the real player. Escape returns to the screen that was open, or to gameplay.

| Example | Controls |
|---|---|
| Orbit | Left drag rotates, right drag pans, wheel zooms. The panel sizes the region and resets the camera; `+`/`-` changes the horizontal region, Page Up/Down extends its height, Home resets camera rotation and zoom. |
| FPS | The panel shows the camera's position and speed. Left click captures the pointer; WASD moves, Space/Shift goes up/down, Ctrl accelerates, wheel changes speed. Escape first releases capture; another Escape returns. Right drag pans while uncaptured. |
| Gizmo | Click selects a block, drag elsewhere orbits, right drag pans, wheel zooms. The panel picks the operation, space and snap, clears the selection, undoes and redoes; `T`/`R`/`S` selects translate/rotate/scale, Tab switches local/world, `G` toggles snap, Ctrl+Z undoes, Ctrl+Y or Ctrl+Shift+Z redoes, Delete clears selection. |
| World gizmo | A box four blocks ahead, with the gizmo drawn in the world, dimmed where blocks hide it. Drag a handle to move, rotate or scale the box; Ctrl inverts snapping while dragging, and a right click or Escape puts it back. The panel picks the operation, space and snap, shows the position and the committed drags, and resets the box. |

`SceneTestAnchor` locates terrain even when the player is flying. The gizmo's saved transforms and
history are preview-only. Picking uses translated unit cubes, as in the original demo; rotation and
scale are not applied to the picking bounds. Each screen releases its render target and any pointer
capture on removal. See the [scene guide](https://gitlab.lacaleche.cc/loccamy/java/glue-docs/-/blob/main/src/content/docs/rendering/scene-viewport.md).

## Fabric client tests

[`InventoryClientTest`](src/test/e2e/java/fr/lacaleche/glue/testmod/gametest/InventoryClientTest.java)
is a sequential `FabricClientGameTest` using the new `glue-gametest` helpers. It creates a fresh
world, opens the survival inventory through its key binding, moves items with mouse input, checks
client and server state, and captures the rendered inventory. It also checks slot coordinates after
a resize and recipe-book layout change.

```powershell
.\gradlew.bat :glue-showcase:listClientTests
.\gradlew.bat :glue-showcase:clientTest
```

The test mod lives under `src/test/e2e`, separately from the showcase's published resources.
The isolated profile and screenshots are under `build/run/<task-name>/` and are cleared on the
next run of that task. Each client task has a ten-minute timeout. The main showcase no longer depends on
`glue-gametest`; only its test source set does.

Java implementations of `FabricClientGameTest` are discovered automatically, including inherited
implementations and static nested classes. Add the class under `src/test/e2e/java`; no build map or
JSON registration is needed. `@ClientTestSpec` optionally specifies a short name or `explicitOnly`.
The default run selects all tests without that flag. `listClientTests` lists the complete suite
without opening Minecraft.

Select one or more discovered tests by short name, class name, or wildcard:

```powershell
.\gradlew.bat :glue-showcase:clientTest --tests inventory --tests scenes
.\gradlew.bat :glue-showcase:clientTestSodium --tests InventoryClientTest
.\gradlew.bat :glue-showcase:clientTestIris --tests viewport-sky
```

| Selection | Coverage / prerequisites |
|---|---|
| `inventory` | Real inventory input, client/server synchronization, resize and stale handles. |
| `ui` | The developer menu on the title screen and in a world, its pages and widgets driven through real input, and a panel screen beside the running world. |
| `graphics-options` | The showcase's options page: opened by its button in the video settings, then closed back to them. Its preset sets the other rows in place, by mouse, with Shift and by keyboard; each row is then set by hand, and keeps its value once the page is opened again. With Sodium installed, the video settings must be Sodium's. |
| `scenes` | Orbit/FPS/gizmo previews opened as `/showcase scene` opens them, their controls, undo/redo and target disposal, and a gizmo dragged in a preview and in the world. |
| `shapes` | Every state of `test_shape` gets its generated outline and collision, on the server and the client; the Occamod chair's sixteen turns and the stove's separate collision follow their models. |
| `demo-blocks` | The demo blocks drawn through Glue's pipelines: the shader block's sword has the look of each one, the hologram turns the shards blue, the additive sprites show and not only their halo. |
| `viewport-sky` | Full-window and inset sky views, day/night and Nether; Iris optional. |
| `viewport-edges` | A viewport away from every window edge shows the window's view up to its four corners and nothing past them: drawn by the game's loop, outside it, and under a screen's blur. |
| `world-draws` | Shapes drawn onto the world stay behind a wall, in four modes: classic transparency, improved transparency (which Iris turns off under a pack), chunk borders shown, after a resource reload. Also a pipeline compiled from text as the level is drawn, the log of one that does not compile, the bloom's halo, and the scene's colour and depth copies. |
| `hand-draws` | What an item submits through a pipeline from the first-person hand: the pipeline draws it, a shader pack keeps its own look, and a `RenderType` created with a binder is refused. |
| `world-gizmos` | What a block hides of a gizmo of the world shows dimmed, the rest in full. |
| `world-effects` | The outline of the targeted block, and each of the showcase's full-screen effects, which must change the image, then leave it as it was. |
| `post-effects` | A full-screen effect covers the hand, the fire over the screen, a glowing entity's outline and what `POST_WORLD_RENDER` draws, but not the interface. Asked for by Glue and by the server, it is drawn once; two timed effects on one post effect show the last one played; one that fails is left out until the next reload, and logged once. Also in a viewport, and with a target kept from frame to frame. |
| `redirected-scene` | A scene drawn into a target of the test's own: a block and a sprite land there, the game's target does not change. |
| `iris-switch` | `IrisTest` turns the shaders on and off and puts them back as found, with and without a pack that loads; Iris profile, with a pack. |
| `film` | A half orbit and a crane up, filmed to `films/showcase.mp4` in the run directory; needs ffmpeg. |
| `native-dialogs` | Human-assisted: cancel the open/save/folder OS dialogs. |

Every client-test task copies [`src/test/assets`](src/test/assets/README.md) into its profile before
launch. Put configuration, shaderpacks, resource packs and world fixtures there using normal game
directory paths. `config/iris.properties` selects the shaderpack by its ordinary Iris filename;
the default fixture name is `shaderpacks/test-shaderpack`. Third-party packs/worlds are local,
Git-ignored assets; small configuration fixtures remain versioned. They never enter published jars.
Each task also creates its own selected test-mod jar, so two profiles in the same Gradle invocation
can select different tests without overwriting shared resources.

Tests prepare their own worlds and rendering arenas; no existing save is required. Fabric runs
selected tests sequentially and stops on the first failure. `WorldClientTest` captures failures
and closes the world; rendering scenarios clean up viewport state in `finally` blocks.
See the [helper guide](../glue-gametest/README.md) for API, registration and assertion semantics.

`auto` (the default) selects every scenario in the table but the last three, which use
`@ClientTestSpec(explicitOnly = true)` and require explicit selection.
`all` or `*` includes them as well. An unknown or ambiguous selector fails before the game launches;
use the full binary class name from `listClientTests` to disambiguate a short name.

## Demo blocks

| Block | Shows | Block entity |
|---|---|---|
| `test_outline` | data-driven outline, `GlueVoxelShape`, transform stack | `TickingBlockEntity` |
| `test_spinning` | animated orbit rendering via transform stack, the orbiting items through a `GluePipeline` | `TickingBlockEntity` |
| `test_shader`  | cycle an item through every `GluePipeline` (right-click) | `TestShaderBlockEntity` (stateful) |
| `test_additive_sprite` | overlapping additive sprites without depth write | `TestAdditiveSpriteBlockEntity` |
| `test_shape`   | outline and collision generated from its four models, per facing (right-click cycles) | — (no entity) |
| `test_chair`   | Occamod's chair, placed in sixteen directions, its outline voxelized between quarter turns | `TickingBlockEntity` |
| `test_stove`   | Occamod's stove, outline from its drawn model and collision from a simpler one (right-click lights it) | — (no entity) |

`test_shape`, `test_chair` and `test_stove` declare no shape in Java. `.\gradlew.bat :glue-showcase:runDatagen` regenerates
`src/main/generated/glue/shapes/` from their blockstates and models; run it after changing either.

Blocks that only need an animation clock, or a renderer as the chair does, share **`TickingBlockEntity`**; two keep a dedicated
entity — `test_shader` for its cycling index, `test_additive_sprite` for its sprite animation.

Every demo block has a matching blockstate, item definition, self-drop loot table, translation, and
pickaxe mining tag. The standalone **Transform Preset Tool** stores a `TransformationComponent` on
its stack: right-click cycles readable translation, rotation, and scale presets; sneak-right-click
resets to identity. Its lore and glint make the synchronized component state visible without opening
an NBT inspector.

## Post-processing: the two layers

A full-screen effect is one of the game's post effects. Glue adds a layer above it: a timed effect, which
shows a post effect for a number of ticks and changes its uniforms meanwhile. `departure_vortex` has both:

```
glue/timed_effects/<name>.json   Glue's TimedPostEffect — duration, curve, the uniform block
                                 that receives the progress
        │  post_effect: the id of
        ▼
post_effect/<name>.json          the game's post effect — passes, inputs, uniforms
        │  fragment_shader: the id of
        ▼
shaders/post/<name>.fsh          GLSL fragment shader
```

`PostEffects` shows both: `add` and `remove` for a post effect that stays on, `play` for a timed effect.
The `/showcase effects` commands cover each case, all named in `render/ShowcasePostEffects.java`:

- **`blur`, `grayscale`** — a post effect alone, switched on and off.
- **`vortex`, `pulse`** — a timed effect from a file, played by its id: `departure_vortex`, and `denial_pulse`, which
  plays the post effect `end_locked_pulse` with its curve backwards.
- **`chromatic`** — a timed effect built in Java, that writes its progress alone, as a file does.
- **`shattered`** — a timed effect that writes values of its own, which only Java can.
- **`impact`** — a timed effect that writes nothing: a post effect as its JSON has it, for a few ticks.

The three built in Java are registered through `TimedEffectRegistry`, so they too can be played by id.
