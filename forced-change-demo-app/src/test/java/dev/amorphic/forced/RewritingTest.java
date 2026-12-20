package dev.amorphic.forced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.amorphic.addressing.Address;
import dev.amorphic.builds.Rewrite;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.HttpSenderExecutionContextView;

/** What a rewrite may not do, whatever an AI wrote in it. */
class RewritingTest {

    private static final String HEAD = """
            type: specs.openrewrite.org/v1beta/recipe
            name: kitchen.Change
            displayName: Change
            description: Changes something.
            recipeList:
            """;

    @TempDir
    static Path folder;

    private static Path sources;
    private static Path library;

    @BeforeAll
    static void start() throws IOException {
        sources = Files.createDirectories(folder.resolve("src"));
        Files.createDirectories(sources.resolve("kitchen"));
        Files.writeString(sources.resolve("kitchen/Soup.java"), "package kitchen;\n\nclass Soup {\n    int salt() {\n        return 1;\n    }\n}\n");
        library = folder.resolve("none.jar");
        new JarOutputStream(Files.newOutputStream(library)).close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "import org.openrewrite.Recipe;\npublic class Change extends Recipe {\n}\n",
            "name: kitchen.Change\npublic class Change extends org.openrewrite.Recipe {\n}\n"})
    void aProgramIsRefused(String program) {
        assertThrows(Rewriting.Refused.class, () -> apply(program));
    }

    @Test
    void aRuleNobodyKnowsIsRefused() {
        assertThrows(Rewriting.Refused.class, () -> apply(HEAD + "  - kitchen.NoSuchRule\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "  - org.openrewrite.DeleteSourceFiles:\n      filePattern: '**/*.java'\n",
            "  - org.openrewrite.RenameFile:\n      fileMatcher: '**/Soup.java'\n      fileName: Stew.java\n",
            "  - org.openrewrite.text.CreateTextFile:\n      fileContents: hello\n      relativeFileName: new.txt\n"})
    void itMayOnlyEditTheFilesItIsGiven(String rule) throws IOException {
        var refused = assertThrows(Rewriting.Refused.class, () -> apply(HEAD + rule));
        assertTrue(refused.getMessage().contains("only edit the files it is given"), refused.getMessage());
        try (var files = Files.list(sources.resolve("kitchen"))) {
            assertEquals(List.of("Soup.java"), files.map(file -> file.getFileName().toString()).toList());
        }
    }

    @Test
    void nothingMayBeDownloaded() {
        var view = HttpSenderExecutionContextView.view(Rewriting.context());
        for (var sender : List.of(view.getHttpSender(), view.getLargeFileHttpSender())) {
            assertThrows(Rewriting.Refused.class, () -> sender.send(sender.get("http://localhost:1/rules").build()));
        }
    }

    private static void apply(String text) throws IOException {
        new Rewriting().apply(new Rewrite(Address.parse("pkg:rewrite/change@1.0"), Address.parse("pkg:library/pan@1.0"),
                Address.parse("pkg:library/pan@1.1"), text, new Rewrite.Made("a test", 1, 1),
                List.of(new Rewrite.Example("class A {\n}\n", null))), library, sources, folder.resolve("out"));
    }
}
