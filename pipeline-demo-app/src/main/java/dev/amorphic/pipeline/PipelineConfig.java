package dev.amorphic.pipeline;

import java.nio.file.Files;

import dev.amorphic.planner.PlanRecipe;

import dev.amorphic.delivery.DeliveryLog;

import dev.amorphic.catalogue.FileCatalogue;

import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.pipeline.data.DatasetStore;
import dev.amorphic.pipeline.steps.TeamSteps;
import dev.amorphic.topology.TopologyLog;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the app: the demo's catalogue (read once at start; it changes only by decision, and slice 0 makes none),
 * the store, the teams' steps, and the composer that runs the report's recipe from the catalogue.
 */
@Configuration
class PipelineConfig {

    static final Address APP = Address.parse("pkg:pipeline/pipeline-demo-app@0.1?lang=java");
    static final Address CATALOGUE = Address.parse("pkg:catalogue/pipeline");
    static final Address WORKSHOP = Address.parse("pkg:catalogue/pipeline-workshop");

    @Bean
    Instance self(@Value("${pipeline.instance}") String identity) {
        return Instance.deployed(APP, identity, null);
    }

    @Bean
    CatalogueCopy catalogue(@Value("${pipeline.env}") Path env) {
        return CatalogueLog.read(env.resolve("catalogue.yaml")).fold(CATALOGUE);
    }

    /**
     * The workshop (slice 6): where the planner adds its recipe, private to it, and where a person widens it to shadow
     * by hand, on trial beside the published recipe. Kept in the run's records, made empty on first start; checked
     * every second, and before each night's run.
     */
    @Bean(destroyMethod = "close")
    FileCatalogue workshop(@Value("${pipeline.records}") Path records) throws java.io.IOException {
        Path file = records.resolve("workshop.yaml");
        if (!Files.exists(file)) {
            Files.createDirectories(records);
            Files.writeString(file, """
                    # The demo's workshop: recipes on their way in. The planner adds its recipe here, private to it;
                    # ./demo shadow widens it to shadow by hand, on trial beside the published recipe.
                    changes:
                      - entry: pkg:catalogue/pipeline-workshop
                        about: { description: "Recipes on their way in: tried in shadow before they are published." }
                    """);
        }
        return new FileCatalogue(file, WORKSHOP).writers(java.util.Set.of(PlanRecipe.PLANNER, "governor"))
                .start(java.time.Duration.ofSeconds(1));
    }

    @Bean
    DeliveryLog deliveryLog(@Value("${pipeline.records}") Path records) {
        return new DeliveryLog(records.resolve("deliveries.jsonl"));
    }

    @Bean
    Deliveries deliveries(DeliveryLog log, DatasetStore store, CatalogueCopy catalogue, FileCatalogue workshop) {
        return new Deliveries(log, store, () -> catalogue, workshop::current);
    }

    @Bean
    DatasetStore store(@Value("${pipeline.env}") Path env, @Value("${pipeline.records}") Path records) {
        return new DatasetStore(env.resolve("data"), records.resolve("store"));
    }

    @Bean
    TeamSteps teamSteps(Instance self, DatasetStore store) {
        return new TeamSteps(self, store);
    }

    @Bean(destroyMethod = "shutdown")
    java.util.concurrent.ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    @Bean
    TopologyLog topologies(@Value("${pipeline.records}") Path records) {
        return new TopologyLog(records.resolve("topology.jsonl"));
    }

    @Bean
    Composer composer(CatalogueCopy catalogue, FileCatalogue workshop, TeamSteps steps, Executor background,
            Instance self, TopologyLog topologies) {
        // The published recipes and the workshop's: one there at stage shadow runs beside the published one.
        return new Composer(Recipes.among(() -> java.util.stream.Stream.concat(catalogue.catalogue().outcomes().stream(),
                workshop.current().catalogue().outcomes().stream()).toList()), steps, background, topologies,
                InstanceRef.of(self), Clock.systemUTC());
    }

    @Bean
    Problems problems(@Value("${pipeline.env}") Path env) {
        return new Problems(env.resolve("problems.yaml"));
    }

    @Bean
    Explanation explanation(Composer composer, CatalogueCopy catalogue, Problems problems) {
        return new Explanation(composer, catalogue, problems);
    }

    @Bean
    Planning planning(Composer composer, CatalogueCopy catalogue, Problems problems, NightlyRuns runs,
            FileCatalogue workshop) {
        return new Planning(composer, catalogue, problems, runs, workshop);
    }

    @Bean
    NightlyRuns nightlyRuns(Composer composer, CatalogueCopy catalogue, TeamSteps steps, Executor background,
            Instance self, TopologyLog topologies, Deliveries deliveries, @Value("${pipeline.records}") Path records) {
        // The planner's recipe isn't in the catalogue: a composer of its own runs it, on the same steps.
        return new NightlyRuns(composer,
                recipe -> new Composer(Recipes.among(() -> List.of(recipe)), steps, background, topologies,
                        InstanceRef.of(self), Clock.systemUTC()),
                () -> catalogue, records.resolve("runs.jsonl"), Clock.systemUTC()).delivering(deliveries);
    }

    @Bean
    Evidence evidence(NightlyRuns runs, Planning planning) {
        return new Evidence(runs, planning);
    }
}
