package dev.amorphic.making;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Lets one at a time change the records in a folder, even if two programs try at the same moment. Otherwise two commands could
 * each start one, or two people could agree without either seeing that the other had.
 *
 * @param dir where the records are
 */
record Turn(Path dir) {

    /**
     * @param refused what to answer if somebody else has the turn, or nobody can, given why
     */
    <T> T take(Supplier<T> what, Function<String, T> refused) {
        try {
            Files.createDirectories(dir);
            try (FileChannel file = FileChannel.open(dir.resolve("made.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock lock = file.tryLock()) {
                return lock == null ? refused.apply(BUSY) : what.get();
            }
        } catch (OverlappingFileLockException e) {
            return refused.apply(BUSY);
        } catch (IOException e) {
            return refused.apply("nothing can be recorded in " + dir + ": " + e.getMessage());
        }
    }

    private static final String BUSY = "something else is being done here: try again in a moment";
}
