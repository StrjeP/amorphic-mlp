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
import dev.amorphic.expectation.OpenExpectations;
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

    /**
     * The published catalogue (slice 7): the demo's {@code catalogue.yaml} and its schemas, copied into the run's
     * records on first start, so the governor can append to it (publishing, falling back) without touching the
     * committed file. Checked every second, and before each night's run.
     */
    @Bean(destroyMethod = "close")
    FileCatalogue published(@Value("${pipeline.env}") Path env, @Value("${pipeline.catalogue}") Path catalogue,
            @Value("${pipeline.records}") Path records)
            throws java.io.IOException {
        Path file = records.resolve("catalogue.yaml");
        if (!Files.exists(file)) {
            Files.createDirectories(records.resolve("schemas"));
            try (var schemas = Files.list(env.resolve("schemas"))) {
                for (Path schema : schemas.toList()) {
                    Files.copy(schema, records.resolve("schemas").resolve(schema.getFileName()),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.copy(catalogue, file);
        }
        // The governor; Reporting, who publishes its fix's step (slice 9); and Stock, who starts the books (act 2).
        return new FileCatalogue(file, CATALOGUE).writers(java.util.Set.of(Governance.GOVERNOR, Fixes.REPORTING,
                Books.STOCK))
                .start(java.time.Duration.ofSeconds(1));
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
        return new FileCatalogue(file, WORKSHOP).writers(java.util.Set.of(PlanRecipe.PLANNER, "governor",
                Fixes.REPORTING))
                .start(java.time.Duration.ofSeconds(1));
    }

    @Bean
    DeliveryLog deliveryLog(@Value("${pipeline.records}") Path records) {
        return new DeliveryLog(records.resolve("deliveries.jsonl"));
    }

    @Bean
    Deliveries deliveries(DeliveryLog log, DatasetStore store, FileCatalogue published, FileCatalogue workshop) {
        return new Deliveries(log, store, published::current, workshop::current);
    }

    @Bean
    DatasetStore store(@Value("${pipeline.data}") Path data, @Value("${pipeline.records}") Path records) {
        return new DatasetStore(data, records.resolve("store"));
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

    /**
     * The published recipes and the workshop's: one there at stage shadow runs beside the published one, a fallback only
     * on the nights it is still held for.
     */
    @Bean
    FallbackGate recipes(FileCatalogue published, FileCatalogue workshop) {
        return new FallbackGate(Recipes.among(() -> java.util.stream.Stream.concat(
                published.current().catalogue().outcomes().stream(),
                workshop.current().catalogue().outcomes().stream()).toList()));
    }

    @Bean
    Composer composer(FallbackGate recipes, TeamSteps steps, Executor background, Instance self,
            TopologyLog topologies) {
        return new Composer(recipes, steps, background, topologies, InstanceRef.of(self), Clock.systemUTC());
    }

    @Bean
    Problems problems(@Value("${pipeline.env}") Path env) {
        return new Problems(env.resolve("problems.yaml"));
    }

    @Bean
    Explanation explanation(Composer composer, FileCatalogue published, Problems problems) {
        return new Explanation(composer, published::current, problems);
    }

    @Bean
    Planning planning(Composer composer, FileCatalogue published, Problems problems, NightlyRuns runs,
            FileCatalogue workshop) {
        return new Planning(composer, published::current, problems, runs, workshop);
    }

    @Bean
    NightlyRuns nightlyRuns(Composer composer, FileCatalogue published, TeamSteps steps, Executor background,
            Instance self, TopologyLog topologies, Deliveries deliveries, Governance governance, FallbackGate recipes,
            @Value("${pipeline.records}") Path records) {
        // The planner's recipe isn't in the catalogue: a composer of its own runs it, on the same steps.
        return new NightlyRuns(composer,
                recipe -> new Composer(Recipes.among(() -> List.of(recipe)), steps, background, topologies,
                        InstanceRef.of(self), Clock.systemUTC()),
                published::current, records.resolve("runs.jsonl"), Clock.systemUTC()).delivering(deliveries)
                .governed(governance, recipes);
    }

    @Bean
    Governance governance(FileCatalogue published, FileCatalogue workshop, Deliveries deliveries, DeliveryLog log,
            @Value("${pipeline.records}") Path records) {
        return new Governance(published, workshop, deliveries, log, records.resolve("decisions.jsonl"),
                Clock.systemUTC());
    }

    @Bean
    Fixes fixes(FileCatalogue published, FileCatalogue workshop, Deliveries deliveries) {
        return new Fixes(published, workshop, deliveries);
    }

    @Bean
    Books books(Composer composer, FileCatalogue published, Problems problems, NightlyRuns runs, DeliveryLog log,
            DatasetStore store, @Value("${pipeline.env}") Path env, @Value("${pipeline.records}") Path records) {
        Books books = new Books(composer, published, problems, runs, log, store, env, records, Clock.systemUTC());
        return books;
    }

    @Bean
    Outsiders outsiders(@Value("${pipeline.outsiders}") Path program, @Value("${pipeline.env}") Path env,
            @Value("${pipeline.records}") Path records) {
        return new Outsiders(program, env.resolve("outsiders"), records.resolve("post"));
    }

    @Bean
    BookList bookList(FileCatalogue published, DeliveryLog log, DatasetStore store) {
        return new BookList(published, log, store);
    }

    @Bean
    OpenExpectations openExpectations(@Value("${pipeline.records}") Path records) {
        return new OpenExpectations(records.resolve("open-expectations.jsonl"));
    }

    @Bean
    Shops shops(FileCatalogue published, Deliveries deliveries, OpenExpectations open, Outsiders outsiders,
            DatasetStore store, @Value("${pipeline.env}") Path env) {
        return new Shops(published, deliveries, open, outsiders, store, env);
    }

    @Bean
    Orders orders(FileCatalogue published, Outsiders outsiders, Shelves shelves, BookList list, Governance governance,
            OpenExpectations open, DeliveryLog log, DatasetStore store, @Value("${pipeline.env}") Path env) {
        return new Orders(published, outsiders, shelves, list, governance.approvals(), governance.log(), open, log, store,
                env);
    }

    @Bean
    Vat vat(FileCatalogue published, Outsiders outsiders, Orders orders, BookList list, OpenExpectations open,
            DeliveryLog log, DatasetStore store, @Value("${pipeline.env}") Path env) {
        return new Vat(published, outsiders, orders, list, open, log, store, env);
    }

    @Bean
    Popularity popularity(Composer composer, FileCatalogue published, Problems problems, Outsiders outsiders, BookList list,
            Governance governance, OpenExpectations open, DeliveryLog log, DatasetStore store,
            @Value("${pipeline.env}") Path env, @Value("${pipeline.records}") Path records) {
        return new Popularity(composer, published, problems, outsiders, list, governance.approvals(), governance.log(), open,
                log, store, env, records);
    }

    @Bean
    Present present(FileCatalogue published, OpenExpectations open, Shelves shelves, BookList list, Books books,
            Expectations expectations, DeliveryLog log, DatasetStore store, Links links) {
        return new Present(published, open, shelves, list, books, expectations, log, store, links);
    }

    @Bean
    Links links(FileCatalogue published, @Value("${pipeline.env}") Path env) {
        return new Links(published, env);
    }

    @Bean
    Network network(FileCatalogue published, Links links, OpenExpectations open, Expectations expectations, Vat vat, NightlyRuns runs) {
        return new Network(published, links, open, expectations, vat, runs);
    }

    /** What is expected of us, and what we expect of others: looked at each morning, once the night's work is over. */
    @Bean
    Expectations expectations(FileCatalogue published, Outsiders outsiders, BookList list, Orders orders, Vat vat,
            Popularity popularity, OpenExpectations open, Books books, Shops shops, TeamSteps steps, Deliveries deliveries, DeliveryLog log, DatasetStore store, NightlyRuns runs, @Value("${pipeline.env}") Path env,
            @Value("${pipeline.records}") Path records) {
        Expectations expectations = new Expectations(published, outsiders, list, orders, vat, popularity, open, books, shops, runs, deliveries, log, store, env,
                records);
        steps.expecting(shops::owed, shops::missing);
        runs.waitingFor(shops::expect, shops::lastCame).then(report -> {
            books.afterNight(report);
            expectations.afterNight(report.night());
        });
        return expectations;
    }

    @Bean
    Shelves shelves(DeliveryLog log, DatasetStore store, BookList list) {
        return new Shelves(log, store, list);
    }

    @Bean
    Evidence evidence(NightlyRuns runs, Planning planning) {
        return new Evidence(runs, planning);
    }
}
