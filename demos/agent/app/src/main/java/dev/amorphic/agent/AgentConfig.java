package dev.amorphic.agent;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.FileCatalogue;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.expectation.Comparison;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.planner.Clause;
import dev.amorphic.planner.Permission;
import dev.amorphic.topology.TopologyLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the app: the demo's catalogue and workshop, copied into the run's records so that the governor can add to them without
 * touching the committed files; the prompts answering from their recordings; and the composer that runs the recipes.
 */
@Configuration
class AgentConfig {

    static final Address APP = Address.parse("pkg:support/agent-demo-app@0.1?lang=java");

    /** Addresses and clauses are text in what the app answers. */
    @Bean
    SimpleModule addresses() {
        return new SimpleModule("addresses").addSerializer(Address.class, ToStringSerializer.instance)
                .addSerializer(Clause.class, ToStringSerializer.instance);
    }

    @Bean
    Instance self(@Value("${agent.instance}") String identity) {
        return Instance.deployed(APP, identity, null);
    }

    @Bean(destroyMethod = "close")
    FileCatalogue published(@Value("${agent.env}") Path env, @Value("${agent.records}") Path records) throws IOException {
        return open(env, records, "catalogue.yaml", "support", Set.of(Governor.NAME));
    }

    @Bean(destroyMethod = "close")
    FileCatalogue workshop(@Value("${agent.env}") Path env, @Value("${agent.records}") Path records) throws IOException {
        return open(env, records, "workshop.yaml", "support-workshop", Set.of(Governor.NAME, Built.CODING_AGENT, Refiner.NAME));
    }

    /** The run's own copy of a catalogue, made on first start. */
    private static FileCatalogue open(Path env, Path records, String file, String name, Set<String> writers) throws IOException {
        Path copy = records.resolve(file);
        if (!Files.exists(copy)) {
            Files.createDirectories(records.resolve("schemas"));
            try (var schemas = Files.list(env.resolve("schemas"))) {
                for (Path schema : schemas.toList()) {
                    Files.copy(schema, records.resolve("schemas").resolve(schema.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            Files.copy(env.resolve(file), copy);
        }
        return new FileCatalogue(copy, Address.of("catalogue", name)).writers(writers);
    }

    @Bean
    Models models(FileCatalogue published, SupportSteps steps) {
        return new Models(published::current, steps::realises);
    }

    /**
     * What the composer chooses from for a customer's ticket: the published recipes, and the workshop's to compare. One that
     * would send a ticket where nobody has signed for it to go is never among them, whatever its visibility says.
     */
    @Bean
    Recipes recipes(FileCatalogue published, FileCatalogue workshop, Models models) {
        return Recipes.among(() -> Stream.concat(published.current().catalogue().outcomes().stream(),
                workshop.current().catalogue().outcomes().stream().filter(r -> r.isWithdrawn()
                        || models.unsigned(models.versions(r), Permission.Use.SHADOW).isEmpty())).toList());
    }

    @Bean
    Policy policy(@Value("${agent.env}") Path env) {
        return new Policy(env.resolve("policy.md"));
    }

    @Bean
    SupportSteps steps(Instance self, @Value("${agent.env}") Path env, Policy policy) {
        return new SupportSteps(self, env, policy);
    }

    /** The eval set. */
    @Bean
    Tickets tickets(@Value("${agent.env}") Path env) {
        return new Tickets(env.resolve("tickets/eval.yaml"));
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    /**
     * A ticket someone asks to run, or a live one, is recorded: its topology names the prompt that gave each step's answer, and
     * a version on trial answers it too.
     */
    @Bean
    Support support(Recipes recipes, SupportSteps steps, ExecutorService background, Instance self,
            @Value("${agent.records}") Path records) {
        return new Support(composer(recipes, steps, background, self, new TopologyLog(records.resolve("topology.jsonl"))));
    }

    /** The eval set's answers aren't recorded in the topology log: an eval run is evidence of its own ({@link Candidates}). */
    @Bean
    Evals evals(Tickets tickets, FileCatalogue published, SupportSteps steps, ExecutorService background, Instance self, Models models) {
        return new Evals(tickets, new Support(composer(
                Recipes.among(() -> published.current().catalogue().outcomes()), steps, background, self, null)), models);
    }

    /** Every eval run, kept as evidence: the candidates', and the judge's own. */
    @Bean
    EvalRunLog evalRuns(@Value("${agent.records}") Path records) {
        return new EvalRunLog(records.resolve("eval-runs.jsonl"));
    }

    /** The judge the catalogue names, in how it says two support replies are compared. */
    @Bean
    Judge judge(FileCatalogue published, SupportSteps steps, Tickets tickets, EvalRunLog evalRuns, @Value("${agent.env}") Path env) {
        Comparison comparison = published.current().entries().stream().filter(e -> e.address().equals(Support.REPLY))
                .filter(e -> e.aspects().containsKey("comparison")).findFirst()
                .map(e -> Comparison.read(e.aspects().get("comparison").body()))
                .orElseThrow(() -> new IllegalStateException("the catalogue doesn't say how two of " + Support.REPLY + " are compared"));
        return new Judge(comparison, published.current().catalogue(), steps, tickets, env.resolve("judge"), evalRuns, Clock.systemUTC());
    }

    @Bean
    Candidates candidates(FileCatalogue published, Tickets tickets, Evals evals, SupportSteps steps, ExecutorService background,
            Instance self, Judge judge, Models models, EvalRunLog evalRuns) {
        return new Candidates(published::current, evals, recipe -> new Support(composer(
                Recipes.among(() -> List.of(recipe)), steps, background, self, null)),
                steps::instance, tickets.address(), judge, models, evalRuns, Clock.systemUTC());
    }

    @Bean
    Live live(@Value("${agent.env}") Path env, Support support, Recipes recipes, SupportSteps steps, Judge judge,
            @Value("${agent.records}") Path records) {
        return new Live(new Tickets(env.resolve("tickets/live.yaml")), support, recipes, steps::instance, judge, records,
                Clock.systemUTC());
    }

    @Bean
    Wants wants(@Value("${agent.env}") Path env, FileCatalogue published, FileCatalogue workshop, Candidates candidates, Evals evals,
            SupportSteps steps, Models models) {
        return new Wants(env, published, workshop, candidates::serving, evals, steps.running(), models, candidates.evalSet());
    }

    @Bean
    Built built(@Value("${agent.env}") Path env, FileCatalogue workshop, SupportSteps steps, Tickets tickets, EvalRunLog evalRuns) {
        return new Built(env.resolve("deliveries.yaml"), workshop, steps, tickets, evalRuns, Clock.systemUTC());
    }

    @Bean
    Refiner refiner(@Value("${agent.env}") Path env, FileCatalogue published, FileCatalogue workshop) {
        return new Refiner(env.resolve("refinements.yaml"), published, workshop);
    }

    @Bean
    Governor governor(FileCatalogue published, FileCatalogue workshop, Candidates candidates, Live live, Wants wants, Built built,
            Models models, @Value("${agent.env}") Path env, @Value("${agent.records}") Path records) {
        return new Governor(published, workshop, candidates, live, wants, built, models, Together.read(env.resolve("together.yaml")), records, Clock.systemUTC());
    }

    private static Composer composer(Recipes recipes, SupportSteps steps, ExecutorService background, Instance self,
            TopologyLog topologies) {
        return new Composer(recipes, steps, background, topologies, InstanceRef.of(self),
                Clock.systemUTC());
    }
}
