package fr.lacaleche.glue.client.options.internal;

import com.mojang.serialization.Codec;
import fr.lacaleche.glue.client.options.GraphicsOptionsPage;
import fr.lacaleche.glue.client.options.OptionRow;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A {@link GraphicsOptionsPage} as a page of Minecraft's options, reached from the video settings: each section
 * under its yellow bold title, half rows two to a line, a level row as a button. Each change applies at once; a
 * level press changes the values the other rows show, and leaves the rows themselves in place.
 */
@Environment(EnvType.CLIENT)
public final class GraphicsOptionsScreen<S> extends OptionsSubScreen {

    private static final int ROW_WIDTH = 310;
    private static final int ROW_HEIGHT = 20;

    private final GraphicsOptionsPage<S> page;
    /** The level rows' buttons, whose label follows every other change. */
    private final Map<OptionRow.Level<S>, Button> levels = new IdentityHashMap<>();
    /** For each value row, what makes it show its value in some settings. */
    private final List<Consumer<S>> valueRows = new ArrayList<>();
    /** Whether the value rows are being shown settings already in force, which they must not apply again. */
    private boolean showing;

    private GraphicsOptionsScreen(Screen lastScreen, Options options, GraphicsOptionsPage<S> page) {
        super(lastScreen, options, Component.translatable(page.key("title")));
        this.page = page;
    }

    /** The video settings' button that opens {@code page} over {@code videoSettings}. */
    public static <S> Button openButton(OptionsSubScreen videoSettings, GraphicsOptionsPage<S> page) {
        return Button.builder(Component.translatable(page.key("button")), button -> open(videoSettings, page))
                .tooltip(Tooltip.create(Component.translatable(page.key("button.tooltip"))))
                .build();
    }

    /** Shows {@code page} over {@code videoSettings}, the game's or Sodium's, which closing it shows again. */
    public static <S> void open(Screen videoSettings, GraphicsOptionsPage<S> page) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(new GraphicsOptionsScreen<>(videoSettings, minecraft.options, page));
    }

    @Override
    protected void addOptions() {
        S saved = page.saved();
        for (GraphicsOptionsPage.Section<S> section : page.sections()) {
            section.title().ifPresent(this::header);
            List<OptionInstance<?>> halves = new ArrayList<>();
            for (OptionRow<S> row : section.rows()) {
                if (row instanceof OptionRow.Level<S> level) {
                    flush(halves);
                    this.level(level, saved);
                    continue;
                }
                OptionInstance<?> option = option(row, saved);
                if (row.half()) {
                    halves.add(option);
                    if (halves.size() == 2) flush(halves);
                } else {
                    flush(halves);
                    this.list.addBig(option);
                }
            }
            flush(halves);
        }
    }

    /** Lays out the half rows waiting for a partner: two on a line, or one alone. */
    private void flush(List<OptionInstance<?>> halves) {
        if (halves.isEmpty()) return;
        this.list.addSmall(halves.toArray(OptionInstance[]::new));
        halves.clear();
    }

    private void header(Component title) {
        this.list.addHeader(title.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
    }

    private void level(OptionRow.Level<S> level, S saved) {
        Button button = Button.builder(levelMessage(level, saved), pressed -> {
                    page.apply(level.cycle().apply(page.saved(), this.minecraft.hasShiftDown()));
                    this.showSaved();
                })
                .size(ROW_WIDTH, ROW_HEIGHT)
                .tooltip(Tooltip.create(Component.translatable(level.key() + ".tooltip")))
                .build();
        this.levels.put(level, button);
        this.list.addSmall(button, null);
    }

    private static <S> Component levelMessage(OptionRow.Level<S> level, S settings) {
        return CommonComponents.optionNameValue(Component.translatable(level.key()), level.label().apply(settings));
    }

    /** Shows the settings in force on every row. */
    private void showSaved() {
        S saved = page.saved();
        this.showing = true;
        this.valueRows.forEach(row -> row.accept(saved));
        this.showing = false;
        this.showLevels(saved);
    }

    private void showLevels(S saved) {
        this.levels.forEach((level, button) -> button.setMessage(levelMessage(level, saved)));
    }

    /** Puts {@code settings} in force, as a value row was changed, and shows the level they are at. */
    private void apply(S settings) {
        if (this.showing) return;

        page.apply(settings);
        this.showLevels(page.saved());
    }

    /** An option that follows the levels: it shows {@code value} of the settings they set. */
    private <T> OptionInstance<T> following(Function<S, T> value, OptionInstance<T> option) {
        this.valueRows.add(settings -> {
            option.set(value.apply(settings));
            this.resetOption(option);
        });
        return option;
    }

    private OptionInstance<?> option(OptionRow<S> row, S saved) {
        return switch (row) {
            case OptionRow.Slider<S> slider -> slider(slider, saved);
            case OptionRow.Toggle<S> toggle -> following(toggle.get(), OptionInstance.createBoolean(toggle.key(),
                    tooltip(toggle.key()), toggle.get().apply(saved),
                    on -> apply(toggle.with().apply(page.saved(), on))));
            case OptionRow.Choice<S, ?> choice -> choice(choice, saved);
            case OptionRow.Level<S> level -> throw new IllegalArgumentException(level.key() + " is a button");
        };
    }

    /** A slider moving by {@code step} from {@code min}: its positions count steps, so any min fits. */
    private OptionInstance<Integer> slider(OptionRow.Slider<S> slider, S saved) {
        Function<S, Integer> position = settings -> slider.positionOf(slider.get().apply(settings));
        return following(position, new OptionInstance<>(slider.key(), tooltip(slider.key()),
                (caption, at) -> Options.genericValueLabel(caption, slider.label().apply(slider.valueAt(at))),
                new OptionInstance.IntRange(0, slider.positions()),
                position.apply(saved),
                at -> apply(slider.with().apply(page.saved(), slider.valueAt(at)))));
    }

    /** A choice row shows its constant's label alone, with no caption, as Lumos's shadow quality always has. */
    private <E extends Enum<E>> OptionInstance<E> choice(OptionRow.Choice<S, E> choice, S saved) {
        E[] values = choice.type().getEnumConstants();
        return following(choice.get(), new OptionInstance<>(choice.key(), tooltip(choice.key()),
                (caption, value) -> choice.label().apply(value),
                new OptionInstance.Enum<>(List.of(values), Codec.INT.xmap(ordinal -> values[ordinal], Enum::ordinal)),
                choice.get().apply(saved),
                value -> apply(choice.with().apply(page.saved(), value))));
    }

    private static <T> OptionInstance.TooltipSupplier<T> tooltip(String key) {
        return OptionInstance.cachedConstantTooltip(Component.translatable(key + ".tooltip"));
    }
}
