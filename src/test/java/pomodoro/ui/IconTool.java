package pomodoro.ui;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Not a test: draws the app icon from {@link Pomo}. Run it again after changing the mascot:
 * {@code mvn test -Dtest=IconTool -Dicon.write=true}
 */
@EnabledIfSystemProperty(named = "icon.write", matches = "true")
class IconTool {
    private static final int[] SIZES = {16, 24, 32, 48, 64, 128, 256};

    @Test
    void writesTheIconFiles() throws IOException {
        Fx.start();
        List<byte[]> pngs = new ArrayList<>();
        for (int size : SIZES) {
            pngs.add(Fx.call(() -> png(size)));
        }
        writeIco(new File("packaging/pomo.ico"), pngs);
        try (FileOutputStream out = new FileOutputStream("src/main/resources/pomodoro/ui/icon.png")) {
            out.write(pngs.getLast());
        }
    }

    /** Pomo scaled to fill a transparent square of the given size. */
    private static byte[] png(int size) {
        Group pomo = new Group(new Pomo(false));
        var bounds = pomo.getBoundsInParent();
        double scale = size / Math.max(bounds.getWidth(), bounds.getHeight());
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        params.setTransform(Transform.scale(scale, scale));
        WritableImage shot = pomo.snapshot(params, null);

        BufferedImage square = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int w = Math.min(size, (int) shot.getWidth());
        int h = Math.min(size, (int) shot.getHeight());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                square.setRGB((size - w) / 2 + x, (size - h) / 2 + y, shot.getPixelReader().getArgb(x, y));
            }
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(square, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A Windows .ico that holds one PNG per size. All numbers in it are little endian. */
    private static void writeIco(File file, List<byte[]> pngs) throws IOException {
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
            shortLe(out, 0);
            shortLe(out, 1);                    // type: icon
            shortLe(out, pngs.size());
            int offset = 6 + 16 * pngs.size();
            for (int i = 0; i < pngs.size(); i++) {
                out.writeByte(SIZES[i] % 256);  // 256 is written as 0
                out.writeByte(SIZES[i] % 256);
                out.writeByte(0);
                out.writeByte(0);
                shortLe(out, 1);
                shortLe(out, 32);
                intLe(out, pngs.get(i).length);
                intLe(out, offset);
                offset += pngs.get(i).length;
            }
            for (byte[] png : pngs) {
                out.write(png);
            }
        }
    }

    private static void shortLe(DataOutputStream out, int v) throws IOException {
        out.writeShort(Short.reverseBytes((short) v));
    }

    private static void intLe(DataOutputStream out, int v) throws IOException {
        out.writeInt(Integer.reverseBytes(v));
    }
}
