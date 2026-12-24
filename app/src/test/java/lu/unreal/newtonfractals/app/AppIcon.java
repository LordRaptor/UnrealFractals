package lu.unreal.newtonfractals.app;

import lu.unreal.newtonfractals.engine.Cancellation;
import lu.unreal.newtonfractals.engine.Downsampler;
import lu.unreal.newtonfractals.engine.TileData;
import lu.unreal.newtonfractals.engine.TileKernel;
import lu.unreal.newtonfractals.engine.TileRegion;
import lu.unreal.newtonfractals.fractal.newton.NewtonFractal;
import lu.unreal.newtonfractals.json.FileFormatException;
import lu.unreal.newtonfractals.scene.FractalScene;
import lu.unreal.newtonfractals.scene.SceneCodec;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Makes the icon of the app from two scenes, which can be opened and changed in the app itself: {@code icon.json}, and
 * {@code icon-small.json} with fewer details for sizes up to {@link #LARGEST_SMALL}. The square around the center of the view
 * with its height becomes the icon. Run by {@code gradlew :app:appIcon}.
 */
final class AppIcon {

    static final List<Integer> SIZES = AppIcons.SIZES;
    private static final int LARGEST_SMALL = 32;
    /** Radius of the corners, compared to the size. */
    private static final double CORNER = 0.2;
    /** Samples per pixel in each direction, taken in two steps. */
    private static final int SAMPLES_PER_SIDE = 16;

    private AppIcon() {
    }

    /** Arguments: the folder with the scenes, the folder for the PNG files, the .ico file, and the picture for looking at them. */
    public static void main(String[] args) throws IOException, FileFormatException {
        SceneCodec codec = new SceneCodec(List.of(NewtonFractal.INSTANCE));
        FractalScene large = codec.open(Path.of(args[0], "icon.json"));
        FractalScene small = codec.open(Path.of(args[0], "icon-small.json"));
        List<BufferedImage> icons = new ArrayList<>();
        for (int size : SIZES) {
            BufferedImage icon = draw(size <= LARGEST_SMALL ? small : large, size);
            ImageIO.write(icon, "png", Path.of(args[1], "icon-" + size + ".png").toFile());
            icons.add(icon);
        }
        Files.write(Path.of(args[2]), ico(icons));
        ImageIO.write(overview(icons), "png", Path.of(args[3]).toFile());
    }

    private static BufferedImage draw(FractalScene scene, int size) {
        int samples = size * SAMPLES_PER_SIDE;
        TileKernel kernel = scene.definition().createKernel(scene.finalQuality().iterationLimit());
        TileData data = new TileData(kernel.channels(), samples, samples);
        kernel.compute(new TileRegion(scene.viewport().grid(samples, samples), 0, 0, samples, samples), data, Cancellation.NEVER);
        int[] colors = new int[samples * samples];
        scene.coloring().createColoring(scene.definition()).color(data, colors);
        int[] averaged = average(average(colors, samples / 4), size);
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int alpha = (int) Math.round(255 * coverage(x, y, size));
                icon.setRGB(x, y, alpha << 24 | averaged[y * size + x] & 0xFFFFFF);
            }
        }
        return icon;
    }

    private static int[] average(int[] samples, int size) {
        int[] pixels = new int[size * size];
        Downsampler.average(samples, size, size, 4, pixels, 0, size);
        return pixels;
    }

    /** How much of a pixel is inside the rounded square. */
    private static double coverage(int x, int y, int size) {
        double radius = CORNER * size;
        int inside = 0;
        for (int i = 0; i < SAMPLES_PER_SIDE * SAMPLES_PER_SIDE; i++) {
            double px = x + (i % SAMPLES_PER_SIDE + 0.5) / SAMPLES_PER_SIDE;
            double py = y + (i / SAMPLES_PER_SIDE + 0.5) / SAMPLES_PER_SIDE;
            double dx = Math.max(0, Math.abs(px - size / 2.0) - (size / 2.0 - radius));
            double dy = Math.max(0, Math.abs(py - size / 2.0) - (size / 2.0 - radius));
            if (dx * dx + dy * dy <= radius * radius) {
                inside++;
            }
        }
        return (double) inside / (SAMPLES_PER_SIDE * SAMPLES_PER_SIDE);
    }

    /** A Windows icon file. The largest size is a PNG, the others are bitmaps, which every program can read. */
    static byte[] ico(List<BufferedImage> icons) throws IOException {
        List<byte[]> contents = new ArrayList<>();
        for (BufferedImage icon : icons) {
            contents.add(icon.getWidth() == 256 ? png(icon) : bitmap(icon));
        }
        int offset = 6 + 16 * icons.size();
        ByteBuffer file = buffer(offset + contents.stream().mapToInt(content -> content.length).sum());
        file.putShort((short) 0).putShort((short) 1).putShort((short) icons.size());
        for (int i = 0; i < icons.size(); i++) {
            byte side = (byte) icons.get(i).getWidth(); // 256 is written as 0
            file.put(side).put(side).put((byte) 0).put((byte) 0).putShort((short) 1).putShort((short) 32);
            file.putInt(contents.get(i).length).putInt(offset);
            offset += contents.get(i).length;
        }
        contents.forEach(file::put);
        return file.array();
    }

    private static byte[] png(BufferedImage icon) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(icon, "png", out);
        return out.toByteArray();
    }

    /** Rows from bottom to top, followed by a mask with one bit per pixel that only old programs use. */
    private static byte[] bitmap(BufferedImage icon) {
        int size = icon.getWidth();
        int maskRow = Math.ceilDiv(size, 32) * 4;
        ByteBuffer out = buffer(40 + size * size * 4 + maskRow * size);
        out.putInt(40).putInt(size).putInt(2 * size).putShort((short) 1).putShort((short) 32);
        out.position(40);
        for (int y = size - 1; y >= 0; y--) {
            for (int x = 0; x < size; x++) {
                out.putInt(icon.getRGB(x, y));
            }
        }
        for (int y = size - 1; y >= 0; y--) {
            byte[] mask = new byte[maskRow];
            for (int x = 0; x < size; x++) {
                if (icon.getRGB(x, y) >>> 24 < 128) {
                    mask[x / 8] |= (byte) (0x80 >> x % 8);
                }
            }
            out.put(mask);
        }
        return out.array();
    }

    private static ByteBuffer buffer(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    /** Every icon at its real size and enlarged, on a dark and on a light background. */
    private static BufferedImage overview(List<BufferedImage> icons) {
        int cell = 270;
        BufferedImage sheet = new BufferedImage(icons.size() * cell + 10, 2 * (2 * cell + 10), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        for (int half = 0; half < 2; half++) {
            int top = half * sheet.getHeight() / 2;
            g.setColor(half == 0 ? new Color(0x202020) : new Color(0xF3F3F3));
            g.fillRect(0, top, sheet.getWidth(), sheet.getHeight() / 2);
            for (int i = 0; i < icons.size(); i++) {
                BufferedImage icon = icons.get(i);
                int enlarged = icon.getWidth() * (256 / icon.getWidth());
                g.drawImage(icon, 10 + i * cell, top + 10, null);
                g.drawImage(icon, 10 + i * cell, top + 10 + cell, enlarged, enlarged, null);
            }
        }
        g.dispose();
        return sheet;
    }
}
