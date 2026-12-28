package fr.lacaleche.glue.testmod.gametest;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** What a saved screenshot shows. Pixels count from its top left corner, colours are {@code 0xRRGGBB}. */
public record Pixels(BufferedImage image) {

    /** Shading and fog darken a colour but keep the ratio between its channels, so a hue is told by that ratio. */
    private static final double LEAD = 1.5;
    /** Under this much light, out of 255, a colour is too dark to have a hue. */
    private static final int DARK = 24;

    /** The channel that outshines the two others, yellow for red and green together, none for white, grey and black. */
    public enum Hue {
        RED, GREEN, BLUE, YELLOW, NONE
    }

    public static Pixels read(Path png) {
        try {
            BufferedImage image = ImageIO.read(png.toFile());
            if (image == null) throw new IllegalArgumentException("Not an image: " + png);
            return new Pixels(image);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public int width() {
        return this.image.getWidth();
    }

    public int height() {
        return this.image.getHeight();
    }

    public int at(int x, int y) {
        return this.image.getRGB(x, y) & 0xFFFFFF;
    }

    public static Hue hue(int color) {
        int red = red(color);
        int green = green(color);
        int blue = blue(color);
        int most = Math.max(red, Math.max(green, blue));
        if (most < DARK) return Hue.NONE;

        if (red >= LEAD * Math.max(green, blue)) return Hue.RED;
        if (green >= LEAD * Math.max(red, blue)) return Hue.GREEN;
        if (blue >= LEAD * Math.max(red, green)) return Hue.BLUE;
        if (Math.min(red, green) >= LEAD * blue) return Hue.YELLOW;
        return Hue.NONE;
    }

    /** How far two colours are on the channel where they differ most, 0 to 255. */
    public static int distance(int first, int second) {
        int distance = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            distance = Math.max(distance, Math.abs(channel(first, shift) - channel(second, shift)));
        }
        return distance;
    }

    /** The brightest of its channels, 0 to 255. */
    public static int light(int color) {
        return distance(color, 0);
    }

    public static int red(int color) {
        return channel(color, 16);
    }

    public static int green(int color) {
        return channel(color, 8);
    }

    public static int blue(int color) {
        return channel(color, 0);
    }

    /** The mean colour of an area. */
    public int mean(Rectangle area) {
        List<Integer> colors = new ArrayList<>();
        for (int x = area.x; x < area.x + area.width; x++) {
            for (int y = area.y; y < area.y + area.height; y++) {
                colors.add(this.at(x, y));
            }
        }
        return mean(colors);
    }

    public static int mean(List<Integer> colors) {
        int mean = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = shift;
            mean |= (int) colors.stream().mapToInt(color -> channel(color, from)).average().orElseThrow() << shift;
        }
        return mean;
    }

    public static String hex(int color) {
        return String.format("#%06X", color);
    }

    private static int channel(int color, int shift) {
        return color >> shift & 0xFF;
    }
}
