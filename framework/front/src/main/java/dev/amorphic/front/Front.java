package dev.amorphic.front;

import java.net.URI;

/** Something running in front of a module, until it is closed. */
public interface Front extends AutoCloseable {

    /** Where it is asked, on this computer. */
    URI url();

    @Override
    void close();
}
