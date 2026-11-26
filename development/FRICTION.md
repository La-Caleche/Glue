# Glue — friction log

Each place where Glue gets in a dependent mod's way, and each idea put aside for later. One item per
problem: what it is, and what it would take. An item leaves the file when it is done or the maintainer
drops it.

## Rendering

- **`Bloom` has no `glue-docs` page yet.** Glue 3.18.0 adds `Bloom.enabled()` and `Bloom.capture(Runnable)`
  (`shader/bloom/Bloom.java`), shown by the showcase's additive sprite block; the separate `glue-docs`
  repository is not part of this workspace. What it would take: a page there with the capture contract (render
  thread, during world rendering, no depth written, light adding up with 1 as white, on under a shaderpack
  since 3.21.0 but off in its shadow pass).

- **`RenderEvents.WORLD_COMPOSITED` has no `glue-docs` page and no showcase example yet.** Glue 3.20.0 fires it
  from `LevelRendererMixin` once the level's frame graph has run and an Iris pack's final pass is written, and
  `ShaderContext.sceneColorCopy()` returns the pack's image from then on. The separate `glue-docs` repository is
  not part of this workspace. What it would take: a page there with the event's contract (render thread, once per
  level frame, model-view still set, captures composited before `POST_WORLD_RENDER`) and the copy's under a
  pack, and a showcase block that samples the copy from the event.

- **Under Iris, a batch's captures are composited in queue order, with no depth test between them.**
  `GlDirectRenderer.setupBlitState` (`GlDirectRenderer.java:252-263`) blends each capture onto the main
  target with the depth test and depth writes off. So wherever two captures overlap, the one queued later
  lands on top, whatever their depths. Ignis's `debug:vfx/sort_wall` and `debug:vfx/sort_wall_swapped` test
  effects show it: translucent particles behind a wall come out on top of it in the first, and particles in
  front of it come out under it in the second. What it would take: compare each capture's depth with the
  captures already composited (a running depth of the composite), or let the caller order its captures
  from farthest to nearest.
