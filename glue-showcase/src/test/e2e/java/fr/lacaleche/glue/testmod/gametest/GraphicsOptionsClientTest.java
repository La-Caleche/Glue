package fr.lacaleche.glue.testmod.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import fr.lacaleche.glue.client.options.internal.GraphicsOptionsScreen;
import fr.lacaleche.glue.gametest.ClientTest;
import fr.lacaleche.glue.gametest.ClientTestSpec;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.stream.Stream;

import static fr.lacaleche.glue.testmod.gametest.WorldClientTest.require;

/**
 * The showcase's graphics options page, reached as a player does: Options, Video Settings, the page's button, then Done
 * back to the video settings. With Sodium installed, the video settings must be Sodium's.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
@ClientTestSpec("graphics-options")
public final class GraphicsOptionsClientTest implements FabricClientGameTest {

    private static final String SODIUM_SETTINGS = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen";
    private static final String SODIUM_BUTTON = "net.caffeinemc.mods.sodium.client.gui.widgets.CenteredFlatWidget";

    private ClientGameTestContext context;
    private ClientTest game;

    @Override
    public void runTest(ClientGameTestContext context) {
        this.context = context;
        this.game = new ClientTest(context);
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.guiScale().set(2);
            client.resizeGui();
        });
        context.waitForScreen(TitleScreen.class);
        try {
            this.pageOverVideoSettings();
        } finally {
            context.setScreen(() -> null);
        }
    }

    private void pageOverVideoSettings() {
        this.context.setScreen(() -> new OptionsScreen(new TitleScreen(), Minecraft.getInstance().options));
        this.press("options.video");
        String expected = FabricLoader.getInstance().isModLoaded("sodium") ? SODIUM_SETTINGS
                : VideoSettingsScreen.class.getName();
        this.game.expect("video settings", client -> require(expected.equals(shown(client)),
                "The video settings must be " + expected + ", not " + shown(client)));
        Screen videoSettings = this.context.computeOnClient(client -> client.gui.screen());

        // The game's list has the button at its foot. Sodium's shows its own without a scroll.
        this.game.movePointer(videoSettings.width / 2.0, videoSettings.height / 2.0);
        this.context.getInput().scroll(-100);
        this.context.waitTicks(2);
        this.context.takeScreenshot("graphics-options-video-settings");
        this.press("glue-test.options.button");
        this.game.expect("page opened", client -> require(client.gui.screen() instanceof GraphicsOptionsScreen<?>,
                "The button must open the page's screen, not " + shown(client)));
        this.context.takeScreenshot("graphics-options-page");

        this.press("gui.done");
        this.game.expect("page closed", client -> require(client.gui.screen() == videoSettings,
                "Closing the page must come back to the video settings, not to " + shown(client)));
    }

    /** Clicks the widget of the open screen that shows {@code key}'s translation, at the end: Sodium puts an arrow before it. */
    private void press(String key) {
        this.context.waitTicks(2);
        String text = Component.translatable(key).getString();
        double[] centre = this.context.computeOnClient(client -> {
            ScreenRectangle widget = widgets(client.gui.screen()).filter(child -> label(child).endsWith(text)).findFirst()
                    .orElseThrow(() -> new AssertionError("No button \"" + text + "\" in " + shown(client)))
                    .getRectangle();
            return new double[] {widget.left() + widget.width() / 2.0, widget.top() + widget.height() / 2.0};
        });
        this.game.movePointer(centre[0], centre[1]);
        this.context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static Stream<GuiEventListener> widgets(ContainerEventHandler container) {
        return container.children().stream().flatMap(child -> child instanceof ContainerEventHandler inner
                ? Stream.concat(Stream.of(child), widgets(inner)) : Stream.of(child));
    }

    /** What a widget reads, empty for one without a text. Sodium's button has no getter for its own. */
    @SuppressWarnings("PMD.AvoidAccessibilityAlteration")
    private static String label(GuiEventListener widget) {
        if (widget instanceof AbstractWidget button) return button.getMessage().getString();
        if (!FabricLoader.getInstance().isModLoaded("sodium")) return "";

        try {
            Class<?> sodiumButton = Class.forName(SODIUM_BUTTON);
            if (!sodiumButton.isInstance(widget)) return "";

            Field label = sodiumButton.getDeclaredField("label");
            label.setAccessible(true);
            return ((Component) label.get(widget)).getString();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("The label of Sodium's button is not readable", exception);
        }
    }

    private static String shown(Minecraft client) {
        return client.gui.screen() == null ? "no screen" : client.gui.screen().getClass().getName();
    }
}
