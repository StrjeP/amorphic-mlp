package dev.amorphic.front;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import dev.amorphic.access.Handler;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Asks a module the same questions directly and through whatever is in front of it, and compares every answer (spec 09,
 * section 6). A front may change how something is asked, and never what is answered.
 *
 * <p>Each question is asked twice, so this is for a module that only looks things up or works them out. Its answers mustn't
 * depend on the time either.
 */
public final class FrontCheck {

    private static final Duration LONGEST = Duration.ofSeconds(10);
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2)).build();

    private FrontCheck() {}

    /** What came back: an answer, a refusal with its reason, or something that is neither. */
    private record Outcome(Kind kind, JsonNode answer, String words) {

        enum Kind { ANSWERED, REFUSED, NEITHER }

        static Outcome answered(JsonNode answer) {
            return new Outcome(Kind.ANSWERED, answer, "answered " + answer);
        }

        static Outcome refused(String why) {
            return new Outcome(Kind.REFUSED, null, "refused: " + why);
        }

        static Outcome neither(String what) {
            return new Outcome(Kind.NEITHER, null, what);
        }
    }

    /** One question whose two answers weren't the same. */
    public record Difference(JsonNode asked, String directly, String through) {}

    /**
     * What was found.
     *
     * @param asked       how many questions were asked
     * @param differences those whose answers weren't the same
     * @param surprises   what is wrong with the module or its questions: one it should have answered, and didn't, or should
     *                    have refused
     * @param untold      what the module says besides its answer, by the name of the aspect, and the front leaves out
     */
    public record Result(int asked, List<Difference> differences, List<String> surprises, Set<String> untold) {

        public Result {
            differences = List.copyOf(differences);
            surprises = List.copyOf(surprises);
            untold = java.util.Collections.unmodifiableSet(new TreeSet<>(untold));
        }

        /** Only if every answer was the same, and was what the module's owner said it would be. */
        public boolean passed() {
            return differences.isEmpty() && surprises.isEmpty();
        }

        public String inWords() {
            StringBuilder out = new StringBuilder(asked - differences.size() + " of " + asked + " the same");
            differences.forEach(d -> out.append("\n    asked ").append(d.asked()).append("\n        directly:   ").append(d.directly())
                    .append("\n        through it: ").append(d.through()));
            surprises.forEach(s -> out.append("\n    ").append(s));
            if (!untold.isEmpty()) {
                out.append("\n    the caller isn't told the module's ").append(String.join(", ", untold));
            }
            return out.toString();
        }
    }

    /** Asks {@code module}, and whatever answers for it at {@code front}, all the {@code questions}. */
    public static Result run(Handler module, RestForm form, URI front, Questions questions) {
        List<Difference> differences = new ArrayList<>();
        List<String> surprises = new ArrayList<>();
        Set<String> untold = new TreeSet<>();
        for (Questions.Question q : questions.questions()) {
            Outcome directly = directly(module, form, q, untold);
            Outcome through = through(form, front, q);
            if (!directly.equals(through)) {
                differences.add(new Difference(q.ask(), directly.words(), through.words()));
            }
            if (directly.kind() != (q.refused() ? Outcome.Kind.REFUSED : Outcome.Kind.ANSWERED)) {
                surprises.add("the module should have " + (q.refused() ? "refused " : "answered ") + q.ask() + ", and it "
                        + directly.words());
            }
        }
        return new Result(questions.questions().size(), differences, surprises, untold);
    }

    private static Outcome directly(Handler module, RestForm form, Questions.Question q, Set<String> untold) {
        try {
            // A copy, so that a module that changes what it was sent doesn't change the question.
            Envelope reply = module.handle(Envelope.request(new Aspect(form.request(), q.ask().deepCopy())));
            untold.addAll(reply.aspects().keySet());
            untold.removeAll(Set.of(Envelope.PRIMARY_ASPECT, Envelope.CAUSATION));
            // Written and read again, as the other one is, so that only what is said can differ.
            return reply.isError() ? Outcome.refused(reply.errorReason().orElseThrow())
                    : Outcome.answered(Json.READER.readTree(reply.primary().body().toString()));
        } catch (RuntimeException | Error | JsonProcessingException e) {
            return Outcome.neither("broke: " + e);
        }
    }

    private static Outcome through(RestForm form, URI front, Questions.Question q) {
        HttpResponse<String> response;
        try {
            response = CLIENT.send(form.ask(front, q.ask()).timeout(LONGEST).build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            return Outcome.neither("couldn't be reached at " + front + ": " + e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while asking " + front, e);
        }
        String said = "said " + response.statusCode() + " " + response.body();
        try {
            JsonNode body = Json.READER.readTree(response.body());
            return switch (response.statusCode()) {
                case 200 -> Outcome.answered(body);
                case 400 -> body.path("error").isTextual() ? Outcome.refused(body.path("error").asText()) : Outcome.neither(said);
                default -> Outcome.neither(said);
            };
        } catch (JsonProcessingException e) {
            return Outcome.neither(said);
        }
    }
}
