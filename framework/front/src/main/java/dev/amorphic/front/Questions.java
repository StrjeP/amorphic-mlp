package dev.amorphic.front;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The questions that a module's owner keeps beside it, to test whatever is put in front of it. Some of them have to be ones
 * that the module refuses, since a refusal can be passed on wrongly too.
 *
 * <p>What a module answers may depend on its settings, such as which stock list it reads. So the owner keeps samples of those
 * here as well. A test uses them, and never the settings of whoever asked for the module.
 */
public record Questions(List<Question> questions, Map<String, Sample> settings) {

    /** The file they are in, beside the class that starts the module. */
    static final String FILE = "questions.yaml";

    private static final ObjectMapper YAML = YAMLMapper.builder(YAMLFactory.builder().build())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    /** One question, and whether the module should refuse it. */
    public record Question(@JsonProperty(required = true) ObjectNode ask, boolean refused) {}

    /**
     * A setting to test with: some text, or a file that is kept beside the questions, whose path the module is given.
     *
     * @param value the text, or the name of the file
     * @param file  what is in the file; null for text
     */
    public record Sample(String value, byte[] file) {}

    private record Written(List<Question> questions, Map<String, JsonNode> settings) {}

    /** The questions of a module that needs no settings. */
    public Questions(List<Question> questions) {
        this(questions, Map.of());
    }

    public Questions {
        questions = questions == null ? List.of() : List.copyOf(questions);
        settings = Collections.unmodifiableMap(new LinkedHashMap<>(settings));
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

    /** The settings to start the module with. The files among them are written in {@code dir}. */
    public Map<String, String> settings(Path dir) throws IOException {
        Map<String, String> given = new LinkedHashMap<>();
        for (Map.Entry<String, Sample> s : settings.entrySet()) {
            Sample sample = s.getValue();
            given.put(s.getKey(), sample.file() == null ? sample.value()
                    : Files.write(dir.resolve(sample.value()), sample.file()).toString());
        }
        return given;
    }

    /** Reads them from {@code yaml}: {@code questions}, each with what to {@code ask}, and {@code refused} if it should be. */
    public static Questions read(String yaml) {
        return read(yaml, file -> null);
    }

    /** @param beside finds a file kept beside the questions; null if it isn't there */
    private static Questions read(String yaml, Function<String, InputStream> beside) {
        Written written;
        try {
            written = YAML.readValue(yaml, Written.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("the questions can't be read: " + e.getOriginalMessage(), e);
        }
        Map<String, Sample> settings = new LinkedHashMap<>();
        if (written != null && written.settings() != null) {
            written.settings().forEach((name, sample) -> settings.put(name, sample(name, sample, beside)));
        }
        return new Questions(written == null ? null : written.questions(), settings);
    }

    private static Sample sample(String name, JsonNode sample, Function<String, InputStream> beside) {
        if (sample.isTextual()) {
            return new Sample(sample.asText(), null);
        }
        if (!sample.isObject() || sample.size() != 1 || !sample.path("file").isTextual()) {
            throw new IllegalArgumentException("the sample " + name + " is " + sample + ", and has to be some text (does it need"
                    + " quotes?), or { file: its name }");
        }
        String file = sample.path("file").asText();
        if (!file.matches("[A-Za-z0-9_-][A-Za-z0-9._-]*")) {
            throw new IllegalArgumentException("the sample " + name + " is in '" + file + "', which isn't the name of a file"
                    + " beside the questions");
        }
        try (InputStream in = beside.apply(file)) {
            if (in == null) {
                throw new IllegalArgumentException("the sample " + name + " is in " + file + ", and there is no such file beside"
                        + " the questions");
            }
            return new Sample(file, in.readAllBytes());
        } catch (IOException e) {
            throw new IllegalStateException("the sample " + name + " can't be read: " + e.getMessage(), e);
        }
    }

    /** The ones beside {@code starts}, the class that starts a module. */
    public static Questions beside(Class<?> starts) {
        try (InputStream in = starts.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalArgumentException(starts.getName() + " has no " + FILE + " beside it, so nothing can be tested"
                        + " in front of it");
            }
            return read(new String(in.readAllBytes(), StandardCharsets.UTF_8), starts::getResourceAsStream);
        } catch (IOException e) {
            throw new IllegalStateException("the questions beside " + starts.getName() + " can't be read: " + e.getMessage(), e);
        }
    }
}
