package dev.amorphic.forced;

import dev.amorphic.builds.BuildLog;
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

    /** Every service, built and loaded as the app starts, and each build recorded. */
    @Bean
    Services services(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records) throws IOException {
        Services services = Services.start(env, records.resolve("builds"));
        var log = new BuildLog(records.resolve("builds.jsonl"));
        services.all().forEach(service -> log.record(service.build()));
        return services;
    }

    @Bean
    Notices notices(@Value("${forced.env}") Path env, Services services) {
        return new Notices(env.resolve("notices"), services);
    }
}
