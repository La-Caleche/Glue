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
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static fr.lacaleche.glue.testmod.gametest.WorldClientTest.require;

/**
 * The showcase's graphics options page, reached as a player does: Options, Video Settings, the page's button, then Done
 * back to the video settings. With Sodium installed, the video settings must be Sodium's. On the page, the level row
 * sets the others in place, each of them can then be changed, and what is set outlives the page.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
@ClientTestSpec("graphics-options")
public final class GraphicsOptionsClientTest implements FabricClientGameTest {

    private static final String SODIUM_SETTINGS = "net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen";
    private static final String SODIUM_BUTTON = "net.caffeinemc.mods.sodium.client.gui.widgets.CenteredFlatWidget";

    private static final String PAGE = "glue-test.options.";
    /** Its 100 sparks lie between two steps of the slider, which shows the nearest and must not set it. */
    private static final Rows LOW = new Rows("low", 128, false, "dot");
    private static final Rows MEDIUM = new Rows("medium", 512, true, "dot");
    private static final Rows HIGH = new Rows("high", 1024, true, "star");
    private static final Rows BY_HAND = new Rows("custom", 64, true, "star");
    /** Of the page's background, clear of its rows, in the 1280x720 image. */
    private static final Rectangle BACKGROUND = new Rectangle(20, 100, 280, 500);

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
        this.openPage();
        this.levelSetsTheRows();
        this.rowsAreSetByHand();
        this.closePage(videoSettings);
        this.openPage();
        this.expectRows("reopened", BY_HAND);
        this.levelKeepsTheFocus();
        this.levelKeepsTheScroll();
        this.closePage(videoSettings);
    }

    private void openPage() {
        this.press(PAGE + "button");
        this.game.expect("page opened", client -> require(client.gui.screen() instanceof GraphicsOptionsScreen<?>,
                "The button must open the page's screen, not " + shown(client)));
    }

    private void closePage(Screen videoSettings) {
        this.press("gui.done");
        this.game.expect("page closed", client -> require(client.gui.screen() == videoSettings,
                "Closing the page must come back to the video settings, not to " + shown(client)));
    }

    /** Forward through every level, then backward with Shift: the same page, and not a darker one. */
    private void levelSetsTheRows() {
        this.expectRows("opened", MEDIUM);
        int opened = this.background("graphics-options-page");
        for (Rows level : List.of(HIGH, LOW, MEDIUM, HIGH)) {
            this.pressRow("preset");
            this.expectRows("level pressed", level);
        }
        this.context.getInput().holdShift();
        for (Rows level : List.of(MEDIUM, LOW)) {
            this.pressRow("preset");
            this.expectRows("level pressed with Shift", level);
        }
        this.context.getInput().releaseShift();
        int pressed = this.background("graphics-options-pressed");
        require(pressed > 0.8 * opened, "The background went from " + opened + " to " + pressed + " as levels were pressed");
    }

    private void rowsAreSetByHand() {
        this.pressRow("trails");
        this.expectRows("trails set", new Rows("custom", 128, true, "dot"));
        this.pressRow("shape");
        this.expectRows("shape set", new Rows("custom", 128, true, "star"));
        ScreenRectangle slider = this.find(rowOf("sparks"), "sparks");
        this.click(slider.left() + 1, slider.top() + slider.height() / 2.0);
        this.expectRows("sparks set", BY_HAND);
        this.context.waitTicks(20);
        this.expectRows("still set", BY_HAND);
        this.context.takeScreenshot("graphics-options-by-hand");
    }

    private void levelKeepsTheFocus() {
        this.context.getInput().pressKey(InputConstants.KEY_TAB);
        for (Rows level : List.of(LOW, MEDIUM, HIGH, LOW)) {
            this.context.getInput().pressKey(InputConstants.KEY_RETURN);
            this.expectRows("level pressed with Enter", level);
        }
    }

    /** In a window too low for the page. */
    private void levelKeepsTheScroll() {
        this.context.getInput().resizeWindow(1280, 150);
        this.context.waitTicks(2);
        double scroll = this.context.computeOnClient(client -> {
            list(client).setScrollAmount(8);
            return list(client).scrollAmount();
        });
        require(scroll == 8, "The page must be too long for the window, it scrolls to " + scroll);
        this.pressRow("preset");
        this.expectRows("level pressed once scrolled", MEDIUM);
        this.game.expect("scroll kept", client -> require(list(client).scrollAmount() == scroll,
                "The page was scrolled to " + scroll + ", not " + list(client).scrollAmount()));
        this.context.getInput().resizeWindow(1280, 720);
        this.context.waitTicks(2);
    }

    /** Fails unless the page shows its title, these rows and its button, each once. */
    private void expectRows(String when, Rows rows) {
        List<String> expected = List.of(text("title"), row("preset", text("preset." + rows.preset)),
                text("group.sparks"), row("sparks", Component.translatable(PAGE + "sparks.value", rows.sparks).getString()),
                row("trails", CommonComponents.optionStatus(rows.trails).getString()),
                row("shape", text("shape." + rows.shape)), CommonComponents.GUI_DONE.getString());
        this.game.expect(when, client -> {
            List<String> shown = widgets(client.gui.screen()).map(GraphicsOptionsClientTest::label)
                    .filter(label -> !label.isEmpty()).toList();
            require(shown.equals(expected), "The page shows " + shown + " instead of " + expected);
        });
    }

    private static String text(String key) {
        return Component.translatable(PAGE + key).getString();
    }

    private static String row(String key, String value) {
        return CommonComponents.optionNameValue(Component.literal(text(key)), Component.literal(value)).getString();
    }

    private static OptionsList list(Minecraft client) {
        return client.gui.screen().children().stream().filter(OptionsList.class::isInstance).map(OptionsList.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("No list in " + shown(client)));
    }

    private int background(String name) {
        this.context.waitTicks(2);
        return Pixels.light(Pixels.read(this.context.takeScreenshot(name)).mean(BACKGROUND));
    }

    /** Clicks the widget of the open screen that shows {@code key}'s translation, at the end: Sodium puts an arrow before it. */
    private void press(String key) {
        String text = Component.translatable(key).getString();
        this.press(label -> label.endsWith(text), text);
    }

    /** Clicks the row of the page with this name, whatever its value. */
    private void pressRow(String key) {
        this.press(rowOf(key), key);
    }

    private static Predicate<String> rowOf(String key) {
        String name = row(key, "");
        return label -> label.startsWith(name);
    }

    private void press(Predicate<String> labelled, String what) {
        ScreenRectangle widget = this.find(labelled, what);
        this.click(widget.left() + widget.width() / 2.0, widget.top() + widget.height() / 2.0);
    }

    private ScreenRectangle find(Predicate<String> labelled, String what) {
        this.context.waitTicks(2);
        return this.context.computeOnClient(client -> widgets(client.gui.screen())
                .filter(widget -> labelled.test(label(widget))).findFirst()
                .orElseThrow(() -> new AssertionError("No \"" + what + "\" in " + shown(client))).getRectangle());
    }

    private void click(double x, double y) {
        this.game.movePointer(x, y);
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

    /** What the page's rows show, by the end of their translation keys. */
    private record Rows(String preset, int sparks, boolean trails, String shape) {
    }
}
