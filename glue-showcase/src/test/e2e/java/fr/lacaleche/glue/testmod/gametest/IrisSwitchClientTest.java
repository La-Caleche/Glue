package fr.lacaleche.glue.testmod.gametest;

import fr.lacaleche.glue.compat.RenderCompat;
import fr.lacaleche.glue.gametest.ClientTestSpec;
import fr.lacaleche.glue.gametest.IrisTest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** {@link IrisTest} turns the shaders on and off and puts them back as found, whether or not a shader pack loads. */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
@ClientTestSpec(value = "iris-switch", explicitOnly = true)
public final class IrisSwitchClientTest extends WorldClientTest {

    private static final String PACKS = "shaderpacks";
    private static final String PACKS_ASIDE = "shaderpacks-aside";

    @Override
    protected void test() {
        if (!RenderCompat.HAS_IRIS) return;

        this.requireState("As found", true, true);
        try (IrisTest found = new IrisTest(this.context)) {
            found.setEnabled(false);
            this.requireState("Turned off", false, false);
            try (IrisTest off = new IrisTest(this.context)) {
                off.setEnabled(true);
                this.requireState("Turned on", true, true);
            }
            this.requireState("Closed, found off", false, false);

            this.movePacks(PACKS, PACKS_ASIDE);
            requireRefused(found);
            this.requireState("Turned on without a pack", true, false);
            requireRefused(found);
            try (IrisTest withoutPack = new IrisTest(this.context)) {
                withoutPack.setEnabled(false);
                this.requireState("Turned off without a pack", false, false);
            }
            this.requireState("Closed, found on without a pack", true, false);

            found.setEnabled(false);
            this.movePacks(PACKS_ASIDE, PACKS);
        }
        this.requireState("Closed, found on", true, true);
    }

    private static void requireRefused(IrisTest iris) {
        try {
            iris.setEnabled(true);
        } catch (AssertionError refusal) {
            if (refusal.getMessage().contains("no shader pack is in use")) return;
            throw refusal;
        }
        throw new AssertionError("The shaders were turned on without a pack, and nothing said so");
    }

    private void requireState(String when, boolean switchedOn, boolean packInUse) {
        this.context.runOnClient(client -> {
            boolean on = ShaderPack.wanted();
            boolean inUse = RenderCompat.isIrisShaderEnabled();
            require(on == switchedOn && inUse == packInUse, when + ": Iris's switch is " + (on ? "on" : "off")
                    + " and a pack is " + (inUse ? "" : "not ") + "in use");
        });
    }

    /** Renames the packs' folder of the test's own profile, while the shaders are off and no pack is open. */
    private void movePacks(String from, String to) {
        this.context.runOnClient(client -> {
            Path game = client.gameDirectory.toPath();
            try {
                Files.move(game.resolve(from), game.resolve(to));
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        });
    }
}
