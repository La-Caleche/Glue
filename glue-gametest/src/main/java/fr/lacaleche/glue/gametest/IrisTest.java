package fr.lacaleche.glue.gametest;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** A test-thread hold on Iris's own shader switch, put back as it was on close. Requires Iris at runtime. */
@Environment(EnvType.CLIENT)
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class IrisTest implements AutoCloseable {

    private final ClientGameTestContext context;
    private final ClientTest game;
    private final boolean initial;
    private boolean closed;

    public IrisTest(ClientGameTestContext context) {
        this.context = context;
        this.game = new ClientTest(context);
        if (!IrisHooks.loaded()) throw new IllegalStateException("This test requires Iris at runtime");
        this.initial = context.computeOnClient(client -> IrisHooks.shadersEnabled());
    }

    /** Puts the switch back while the test's world is still loaded. */
    @Override
    public void close() {
        if (this.closed) return;
        this.turn(this.initial);
        this.closed = true;
    }

    /**
     * Turns the shaders on or off. Turning them on fails when no shader pack loads; turning them off never does. A pack put
     * there while they were on is loaded only once they are turned off and on again.
     */
    public void setEnabled(boolean enabled) {
        if (this.closed) throw new IllegalStateException("The Iris test scope is closed");
        this.turn(enabled);
        if (enabled && !this.context.computeOnClient(client -> IrisHooks.shaderPackInUse())) {
            throw new AssertionError("Iris's shaders are on, but no shader pack is in use: select a valid one");
        }
    }

    private void turn(boolean on) {
        boolean changed = this.context.computeOnClient(client -> {
            if (IrisHooks.shadersEnabled() == on) return false;
            IrisHooks.setShadersEnabled(on);
            return true;
        });
        if (changed) this.game.waitForWorldFrames(10);
    }
}
