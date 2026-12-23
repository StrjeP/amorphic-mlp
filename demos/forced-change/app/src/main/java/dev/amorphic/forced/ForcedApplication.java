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
        Services services = Services.start(env, records.resolve("builds"));
        return services;
    }

    /** Which builds there have been, what each has shown, and which of them serve. */
    @Bean
    Trials trials(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records, Services services)
            throws IOException {
        return new Trials(env, records, services);
    }

    @Bean
    Patching patching(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records, Services services,
            Trials trials) {
        return new Patching(env, records, env.resolve("recordings"), services, trials);
    }

    @Bean
    Planning planning(Notices notices, Services services, Trials trials, Patching patching) {
        return new Planning(notices, services, trials, patching);
    }

    @Bean
    WaysOut waysOut(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records, Notices notices,
            Services services, Trials trials) throws IOException {
        return new WaysOut(env, records, "long-dates", notices, services, trials);
    }

    @Bean
    Governor governor(Notices notices, Services services, Trials trials, Patching patching, WaysOut ways) {
        return new Governor(notices, services, trials, patching, ways);
    }

    @Bean
    Took took(Governor governor, Services services, Trials trials, Patching patching, WaysOut ways) {
        return new Took(governor, services, trials, patching, ways);
    }

    @Bean
    Hole hole(@Value("${forced.env}") Path env, @Value("${forced.records}") Path records, Services services,
            Notices notices, Trials trials) {
        return new Hole(services, notices, trials, new Cases(env, records));
    }

    @Bean
    Notices notices(@Value("${forced.env}") Path env, Services services) {
        return new Notices(env.resolve("notices"), services);
    }
}
