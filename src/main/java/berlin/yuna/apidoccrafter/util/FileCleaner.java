package berlin.yuna.apidoccrafter.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static berlin.yuna.apidoccrafter.config.Config.getEncoding;

// java:S106 - Standard outputs should not be used directly to log anything
@SuppressWarnings({"java:S106", "java:S1192"})
public class FileCleaner {

    /**
     * Prepares a separate copy for the compatibility parsers.
     *
     * @param path original specification
     * @return a temporary file owned by the caller, or the original path if preprocessing fails
     */
    public static Path cleanFile(final Path path) {
        try {
            final List<String> content = Files.readAllLines(path, getEncoding())
                .stream()
                .filter(line -> !line.matches("^\\s*(//|#).*"))
                .filter(line -> !line.equals("---"))
                .map(line -> line.equals("swagger: \"2.0\"") ? "openapi: 3.0.1" : line)
                .map(line -> line.equals("\"swagger\": \"2.0\"") ? "\"openapi\": \"3.0.1\"" : line)
                .toList();
            final Path target = Files.createTempFile("api-doc-", "-" + path.getFileName());
            try {
                return Files.write(target, content, getEncoding());
            } catch (final IOException e) {
                Files.deleteIfExists(target);
                throw e;
            }
        } catch (final IOException e) {
            System.err.println("[ERROR] Failed to preprocess file [" + path + "] cause [" + e.getClass().getSimpleName() + "] message [" + e.getMessage() + "]");
            return path;
        }
    }

    private FileCleaner() {
        // utility class
    }
}
