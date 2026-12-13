package dev.amorphic.capacity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The capacity demo's app: a nightly sales report, and the disk it slowly fills. */
@SpringBootApplication
public class CapacityApplication {
    public static void main(String[] args) {
        SpringApplication.run(CapacityApplication.class, args);
    }
}
