package fr.lacaleche.glue.testmod.gametest.render;

import fr.lacaleche.glue.client.render.gizmo.Gizmo;
import fr.lacaleche.glue.client.render.gizmo.GizmoOperation;
import fr.lacaleche.glue.client.render.gizmo.GizmoPose;
import fr.lacaleche.glue.client.render.gizmo.GizmoTarget;
import fr.lacaleche.glue.client.render.gizmo.WorldGizmos;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A gizmo in the world, with a shader pack as without: what a block hides of it shows dimmed, the rest in full. It is
 * seen over black, on both sides of the edge of a wall that fills the left half of the view.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class WorldGizmosClientTest extends RenderClientTests.Arena {

    private static final int WALL_Z = 0;
    private static final double BEHIND_THE_WALL = -2;
    private static final double IN_FRONT_OF_THE_WALL = 2;
    /** Small enough, and high enough above the eyes, for the floor not to show behind the rings. */
    private static final int SIZE = 50;
    private static final double ABOVE_THE_EYES = 0.6;
    /** Drawn at 0.3 of its strength, a hidden half comes to 0.54 of the other: a ring's front and back add up. */
    private static final double DIMMED_AT_MOST = 0.75;
    /** How far a pixel is from the same view without the gizmo, out of 255, once the gizmo is on it. */
    private static final int DRAWN = 16;

    @Override
    protected void renderTest() {
        this.world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            BlockState black = Blocks.CONCRETE.pick(DyeColor.BLACK).defaultBlockState();
            for (int x = -12; x <= 12; x++) {
                for (int y = -1; y < 12; y++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, -8), black);
                    if (x < 0) level.setBlockAndUpdate(new BlockPos(x, y, WALL_Z), black);
                }
            }
        });
        this.time(NOON);
        this.pose(0, 0, 4, 180, 0);
        double eyes = this.context.computeOnClient(client -> client.player.getEyeY());
        this.world.getConnection().waitForChunksRender();
        this.toggleHud();
        // The field of view settles over the first ticks in a world: every image has to have the same.
        this.context.waitTicks(20);
        try {
            Pixels nothing = this.lastFrame("world-gizmos-nothing");
            Halves behind = this.show("behind", nothing, eyes, BEHIND_THE_WALL);
            require(behind.overWall > 0.25 * behind.clear, "A block must not hide a gizmo: " + behind);
            require(behind.overWall < DIMMED_AT_MOST * behind.clear,
                    "What a block hides of a gizmo must be dimmed: " + behind);
            Halves inFront = this.show("in-front", nothing, eyes, IN_FRONT_OF_THE_WALL);
            require(inFront.overWall > 0.9 * inFront.clear,
                    "A gizmo in front of a block must show in full: " + inFront);
        } finally {
            this.toggleHud();
        }
    }

    /** Rings around a point in the middle of the view, the same on both sides of it. */
    private Halves show(String name, Pixels nothing, double eyes, double z) {
        Gizmo gizmo = this.context.computeOnClient(client -> {
            Gizmo rings = new Gizmo();
            rings.setOperation(GizmoOperation.ROTATE);
            rings.setSize(SIZE);
            rings.setTarget(new Still(GizmoPose.at(0, eyes + ABOVE_THE_EYES, z)));
            WorldGizmos.show(rings);
            return rings;
        });
        try {
            Pixels shot = this.lastFrame("world-gizmos-" + name);
            int middle = shot.width() / 2;
            return new Halves(drawn(nothing, shot, 0, middle), drawn(nothing, shot, middle, shot.width()));
        } finally {
            this.context.runOnClient(client -> WorldGizmos.hide(gizmo));
        }
    }

    /** How much the gizmo changes the image between two columns, summed over its pixels. */
    private static long drawn(Pixels nothing, Pixels shot, int from, int to) {
        long drawn = 0;
        for (int x = from; x < to; x++) {
            for (int y = 0; y < shot.height(); y++) {
                int distance = Pixels.distance(nothing.at(x, y), shot.at(x, y));
                if (distance > DRAWN) drawn += distance;
            }
        }
        return drawn;
    }

    /** How much a gizmo shows on the side of the wall, and on the other. */
    private record Halves(long overWall, long clear) {
    }

    /** What the gizmo is around. Nobody drags it. */
    private record Still(GizmoPose pose) implements GizmoTarget {

        @Override
        public void preview(GizmoPose pose) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void commit(GizmoPose before, GizmoPose after) {
            throw new UnsupportedOperationException();
        }
    }
}
