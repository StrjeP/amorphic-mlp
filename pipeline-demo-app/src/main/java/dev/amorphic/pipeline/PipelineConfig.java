package dev.amorphic.pipeline;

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

    @Bean
    Instance self(@Value("${pipeline.instance}") String identity) {
        return Instance.deployed(APP, identity, null);
    }

    @Bean
    CatalogueCopy catalogue(@Value("${pipeline.env}") Path env) {
        return CatalogueLog.read(env.resolve("catalogue.yaml")).fold(CATALOGUE);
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
    Composer composer(CatalogueCopy catalogue, TeamSteps steps, Executor background, Instance self,
            TopologyLog topologies) {
        return new Composer(Recipes.among(() -> catalogue.catalogue().outcomes()), steps, background, topologies,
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
    Planning planning(Composer composer, CatalogueCopy catalogue, Problems problems, NightlyRuns runs) {
        return new Planning(composer, catalogue, problems, runs);
    }

    @Bean
    NightlyRuns nightlyRuns(Composer composer, CatalogueCopy catalogue, TeamSteps steps, Executor background,
            Instance self, TopologyLog topologies, @Value("${pipeline.records}") Path records) {
        // The planner's recipe isn't in the catalogue: a composer of its own runs it, on the same steps.
        return new NightlyRuns(composer,
                recipe -> new Composer(Recipes.among(() -> List.of(recipe)), steps, background, topologies,
                        InstanceRef.of(self), Clock.systemUTC()),
                () -> catalogue, records.resolve("runs.jsonl"), Clock.systemUTC());
    }

    @Bean
    Evidence evidence(NightlyRuns runs, Planning planning) {
        return new Evidence(runs, planning);
    }
}
