package dev.amorphic.forced;

import java.io.IOException;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class ForcedApplication {

    public static void main(String[] args) {
        SpringApplication.run(ForcedApplication.class, args);
    }

    /** Every service, built and loaded as the app starts. */
    @Bean
    Services services(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records) throws IOException {
        return Services.start(env, records.resolve("builds"));
    }
}
