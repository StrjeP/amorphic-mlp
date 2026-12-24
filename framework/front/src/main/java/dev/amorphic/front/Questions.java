package dev.amorphic.front;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The questions that a module's owner keeps beside it, to test whatever is put in front of it. Some of them have to be ones
 * that the module refuses, since a refusal can be passed on wrongly too.
 */
public record Questions(List<Question> questions) {

    /** The file they are in, beside the class that starts the module. */
    static final String FILE = "questions.yaml";

    private static final ObjectMapper YAML = YAMLMapper.builder(YAMLFactory.builder().build())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    /** One question, and whether the module should refuse it. */
    public record Question(@JsonProperty(required = true) ObjectNode ask, boolean refused) {}

    private record Written(List<Question> questions) {}

    public Questions {
        questions = questions == null ? List.of() : List.copyOf(questions);
        if (questions.stream().anyMatch(q -> q.ask() == null)) {
            throw new IllegalArgumentException("one of a module's questions doesn't say what to ask");
        }
        if (questions.stream().allMatch(Question::refused) || questions.stream().noneMatch(Question::refused)) {
            throw new IllegalArgumentException("a module's questions need at least one that it answers, and one that it refuses");
        }
        Set<ObjectNode> seen = new HashSet<>();
        for (Question q : questions) {
            if (!seen.add(q.ask())) {
                throw new IllegalArgumentException("the question " + q.ask() + " is there twice");
            }
        }
    }

    /** Reads them from {@code yaml}: {@code questions}, each with what to {@code ask}, and {@code refused} if it should be. */
    public static Questions read(String yaml) {
        Written written;
        try {
            written = YAML.readValue(yaml, Written.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("the questions can't be read: " + e.getOriginalMessage(), e);
        }
        return new Questions(written == null ? null : written.questions());
    }

    /** The ones beside {@code starts}, the class that starts a module. */
    public static Questions beside(Class<?> starts) {
        try (InputStream in = starts.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalArgumentException(starts.getName() + " has no " + FILE + " beside it, so nothing can be tested"
                        + " in front of it");
            }
            return read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("the questions beside " + starts.getName() + " can't be read: " + e.getMessage(), e);
        }
    }
}
