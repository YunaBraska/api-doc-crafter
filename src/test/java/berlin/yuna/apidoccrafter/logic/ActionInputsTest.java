package berlin.yuna.apidoccrafter.logic;

import berlin.yuna.apidoccrafter.App;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ActionInputsTest {

    @TempDir
    Path workspace;

    @Test
    void rejectsOutputContainingTheSource() throws Exception {
        final Path source = Files.createDirectory(workspace.resolve("specs")).resolve("api.yaml");
        Files.writeString(source, "original");

        assertThat(run(".")).isNotZero();
        assertThat(run("specs")).isNotZero();
        assertThat(run("specs/..")).isNotZero();
        assertThat(source).hasContent("original");
    }

    @Test
    void rejectsMissingInputBeforeCleaningOutput() throws Exception {
        final Path previous = Files.createDirectory(workspace.resolve("docs")).resolve("previous.html");
        Files.writeString(previous, "previous");

        assertThat(run("docs")).isNotZero();
        assertThat(previous).hasContent("previous");
        assertThat(workspace.resolve("specs")).doesNotExist();
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void cleaningOutputDoesNotFollowDirectoryLinks() throws Exception {
        final Path input = Files.createDirectory(workspace.resolve("specs"));
        final Path output = Files.createDirectory(workspace.resolve("docs"));
        Files.writeString(input.resolve("keep.txt"), "source");
        Files.createSymbolicLink(output.resolve("link"), input);

        assertThat(run("docs")).isZero();
        assertThat(input.resolve("keep.txt")).hasContent("source");
        assertThat(output.resolve("link")).doesNotExist();
    }

    @Test
    void replacesOldOutputWithTheCurrentSpecification() throws Exception {
        final Path source = Files.createDirectory(workspace.resolve("specs")).resolve("api.yaml");
        final String spec = "openapi: 3.0.1\ninfo:\n  title: %s\n  version: 1.0.0\npaths: {}\n";
        Files.writeString(source, spec.formatted("Original title"));
        assertThat(run("docs")).isZero();
        assertThat(workspace.resolve("docs/original_title.json")).exists();

        Files.writeString(source, spec.formatted("New"));
        assertThat(run("docs")).isZero();
        assertThat(workspace.resolve("docs/new.json")).exists();
        assertThat(workspace.resolve("docs/original_title.json")).doesNotExist();
    }

    @Test
    void writesExtensionsInTheConfiguredOrder() throws Exception {
        final Path source = Files.createDirectory(workspace.resolve("specs")).resolve("api.yaml");
        Files.writeString(source, """
            openapi: 3.0.1
            info:
              title: Example
              version: 1.0.0
            paths: {}
            x-middle: Center
            x-alpha: First
            x-zulu: Last
            """);

        for (final String order : List.of("false", "true", "none")) {
            assertThat(run("docs", Map.of("ADC_SORT_EXTENSIONS", order))).isZero();
            for (final String format : List.of("json", "yaml", "html")) {
                final String result = Files.readString(workspace.resolve("docs/example." + format));
                switch (order) {
                    case "false" -> assertThat(result).containsSubsequence("x-zulu", "x-middle", "x-alpha");
                    case "true" -> assertThat(result).containsSubsequence("x-alpha", "x-middle", "x-zulu");
                    case "none" -> assertThat(result).containsSubsequence("x-middle", "x-alpha", "x-zulu");
                }
            }
        }
    }

    @Test
    void preservesDescendingPathOrderWhenWritingDocumentation() throws Exception {
        final Path source = Files.createDirectory(workspace.resolve("specs")).resolve("api.yaml");
        Files.writeString(source, """
            openapi: 3.0.1
            info:
              title: Example
              version: 1.0.0
            paths:
              /alpha:
                get:
                  responses:
                    '200':
                      description: OK
              /zulu:
                get:
                  responses:
                    '200':
                      description: OK
            """);

        assertThat(run("docs", Map.of("ADC_SORT_PATHS", "false"))).isZero();
        for (final String format : List.of("json", "yaml", "html")) {
            assertThat(Files.readString(workspace.resolve("docs/example." + format))).containsSubsequence("/zulu", "/alpha");
        }
    }

    private int run(final String output) throws IOException, InterruptedException {
        return run(output, Map.of());
    }

    private int run(final String output, final Map<String, String> inputs) throws IOException, InterruptedException {
        final ProcessBuilder command = new ProcessBuilder(
            Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-Duser.home=" + workspace, "-Djava.io.tmpdir=" + workspace,
            "-cp", System.getProperty("java.class.path"), App.class.getName()
        ).directory(workspace.toFile()).redirectErrorStream(true)
            .redirectOutput(workspace.resolve("run.log").toFile());
        command.environment().keySet().removeIf(key -> key.startsWith("ADC_"));
        command.environment().put("ADC_WORK_DIR", "specs");
        command.environment().put("ADC_OUTPUT_DIR", output);
        command.environment().putAll(inputs);
        final Process process = command.start();
        try {
            assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
            return process.exitValue();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
