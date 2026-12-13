package dev.amorphic.agent;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import dev.amorphic.addressing.Address;
import dev.amorphic.addressing.Instance;
import dev.amorphic.agent.steps.SupportSteps;
import dev.amorphic.catalogue.Catalogue;
import dev.amorphic.catalogue.CatalogueCopy;
import dev.amorphic.catalogue.CatalogueLog;
import dev.amorphic.composer.Composer;
import dev.amorphic.composer.Recipes;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.expectation.Comparison;
import dev.amorphic.expectation.EvalRunLog;
import dev.amorphic.topology.TopologyLog;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the app: the demo's catalogue and workshop (read once at start, since nothing changes them yet), the prompts answering from
 * their recordings, and the composer that runs the support reply's recipe.
 */
@Configuration
class AgentConfig {

    static final Address APP = Address.parse("pkg:support/agent-demo-app@0.1?lang=java");

    /** Addresses are text in what the app answers. */
    @Bean
    SimpleModule addresses() {
        return new SimpleModule("addresses").addSerializer(Address.class, ToStringSerializer.instance);
    }

    @Bean
    Instance self(@Value("${agent.instance}") String identity) {
        return Instance.deployed(APP, identity, null);
    }

    @Bean
    CatalogueCopy published(@Value("${agent.env}") Path env) {
        return CatalogueLog.read(env.resolve("catalogue.yaml")).fold(Address.of("catalogue", "support"));
    }

    @Bean
    Catalogue catalogue(CatalogueCopy published) {
        return published.catalogue();
    }

    @Bean
    SupportSteps steps(Instance self, @Value("${agent.env}") Path env) {
        return new SupportSteps(self, env, new Policy(env.resolve("policy.md")));
    }

    @Bean
    Tickets tickets(@Value("${agent.env}") Path env) {
        return new Tickets(env.resolve("tickets/eval.yaml"));
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService background() {
        return Executors.newFixedThreadPool(2);
    }

    /** A ticket someone asks to run is recorded: its topology names the prompt that gave each step's answer. */
    @Bean
    Support support(Catalogue catalogue, SupportSteps steps, ExecutorService background, Instance self,
            @Value("${agent.records}") Path records) {
        return new Support(composer(catalogue, steps, background, self, new TopologyLog(records.resolve("topology.jsonl"))));
    }

    /** The eval set's answers aren't recorded in the topology log: an eval run is evidence of its own ({@link Candidates}). */
    @Bean
    Evals evals(Tickets tickets, Catalogue catalogue, SupportSteps steps, ExecutorService background, Instance self) {
        return new Evals(tickets, new Support(composer(catalogue, steps, background, self, null)));
    }

    /** Every eval run, kept as evidence: the candidates', and the judge's own. */
    @Bean
    EvalRunLog evalRuns(@Value("${agent.records}") Path records) {
        return new EvalRunLog(records.resolve("eval-runs.jsonl"));
    }

    /** The judge the catalogue names, in how it says two support replies are compared. */
    @Bean
    Judge judge(CatalogueCopy published, SupportSteps steps, Tickets tickets, EvalRunLog evalRuns, @Value("${agent.env}") Path env) {
        Comparison comparison = published.entries().stream().filter(e -> e.address().equals(Support.REPLY))
                .filter(e -> e.aspects().containsKey("comparison")).findFirst()
                .map(e -> Comparison.read(e.aspects().get("comparison").body()))
                .orElseThrow(() -> new IllegalStateException("the catalogue doesn't say how two of " + Support.REPLY + " are compared"));
        return new Judge(comparison, published.catalogue(), steps, tickets, env.resolve("judge"), evalRuns, Clock.systemUTC());
    }

    /** The workshop is read here, not shared as a bean: nothing but the judging of candidates may look in it. */
    @Bean
    Candidates candidates(CatalogueCopy published, Tickets tickets, Evals evals, SupportSteps steps, ExecutorService background,
            Instance self, Judge judge, EvalRunLog evalRuns, @Value("${agent.env}") Path env) {
        CatalogueCopy workshop = CatalogueLog.read(env.resolve("workshop.yaml"))
                .fold(Address.of("catalogue", "support-workshop"));
        return new Candidates(published, workshop, evals, recipe -> new Support(new Composer(
                Recipes.among(() -> List.of(recipe)), steps, background, null, InstanceRef.of(self), Clock.systemUTC())),
                steps::instance, tickets.address(), judge, evalRuns, Clock.systemUTC());
    }

    @Bean
    Governor governor(Candidates candidates) {
        return new Governor(candidates);
    }

    private static Composer composer(Catalogue catalogue, SupportSteps steps, ExecutorService background, Instance self,
            TopologyLog topologies) {
        return new Composer(Recipes.among(catalogue::outcomes), steps, background, topologies, InstanceRef.of(self),
                Clock.systemUTC());
    }
}
