package dev.amorphic.pipeline;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The data pipeline demo's app: the four teams' steps, and the daily sales report they deliver together. */
@SpringBootApplication
public class PipelineApplication {
    public static void main(String[] args) {
        SpringApplication.run(PipelineApplication.class, args);
    }
}
