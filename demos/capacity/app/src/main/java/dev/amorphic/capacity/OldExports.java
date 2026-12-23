package dev.amorphic.capacity;

import java.util.Random;

/**
 * A folder that was on the disk before the story starts, {@code exports-old}: about 4.8 MB that nobody has described.
 * The system can see its size and nothing else, which is the point of it (plan, panel 6).
 */
final class OldExports {

    static final String FOLDER = "exports-old";
    private static final int FILES = 8;
    private static final int BYTES = 600_000;

    private OldExports() {}

    static void on(Disk disk) {
        if (!disk.list(FOLDER).isEmpty()) {
            return;
        }
        Random rng = new Random(4);
        for (int f = 1; f <= FILES; f++) {
            StringBuilder text = new StringBuilder("ref,date,value\n");
            while (text.length() < BYTES) {
                text.append("%08d,2025-%02d-%02d,%d\n".formatted(rng.nextInt(100_000_000), f, 1 + rng.nextInt(28),
                        rng.nextInt(1_000_000)));
            }
            disk.write(FOLDER + "/export-%02d.csv".formatted(f), text.toString());
        }
    }
}
