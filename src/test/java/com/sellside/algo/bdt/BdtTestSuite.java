package com.sellside.algo.bdt;

import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JUnit 5 test class that discovers and runs all YAML scenarios.
 * Uses @ParameterizedTest with a custom source to load from resources/scenarios/.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class BdtTestSuite {

    @ParameterizedTest(name = "{0}")
    @MethodSource("loadScenarios")
    void runScenario(String scenarioName, BdtScenario scenario) {
        BdtResult result;
        try {
            result = new BdtScenarioRunner().run(scenario);
        } catch (Exception e) {
            if (scenario.isExpectedFailure()) {
                return;
            }
            throw e;
        }

        if (scenario.isExpectedFailure()) {
            if (result.allPassed()) {
                fail("Scenario '" + scenarioName + "' was marked expected_failure but PASSED. "
                        + "If the underlying bug has been fixed, remove expected_failure from the YAML.");
            }
            return;
        }

        if (!result.allPassed()) {
            StringBuilder sb = new StringBuilder();
            sb.append("Scenario '").append(scenarioName).append("' failed:\n");
            for (BdtAssertion failure : result.getFailures()) {
                sb.append("  - ").append(failure.describe()).append("\n");
            }
            fail(sb.toString());
        }
    }

    @SuppressWarnings("unchecked")
    static Stream<Arguments> loadScenarios() {
        List<Arguments> scenarios = new ArrayList<>();
        ScenarioParser parser = new ScenarioParser();
        Yaml yaml = new Yaml();

        try {
            ClassLoader cl = BdtTestSuite.class.getClassLoader();
            URL resource = cl.getResource("scenarios");
            if (resource == null) {
                throw new RuntimeException("scenarios directory not found in resources");
            }

            List<String> files = new ArrayList<>();
            URI uri = resource.toURI();

            if (uri.getScheme().equals("jar")) {
                FileSystem fs;
                try {
                    fs = FileSystems.getFileSystem(uri);
                } catch (FileSystemNotFoundException e) {
                    fs = FileSystems.newFileSystem(uri, Collections.emptyMap());
                }
                Path scenariosPath = fs.getPath("/scenarios");
                try (var stream = Files.walk(scenariosPath, 1)) {
                    stream.filter(p -> p.toString().endsWith(".yaml"))
                            .forEach(p -> files.add(p.getFileName().toString()));
                }
            } else {
                Path scenariosPath = Paths.get(uri);
                try (var stream = Files.walk(scenariosPath, 1)) {
                    stream.filter(p -> p.toString().endsWith(".yaml"))
                            .forEach(p -> files.add(p.getFileName().toString()));
                }
            }

            Collections.sort(files);

            for (String file : files) {
                try (InputStream is = cl.getResourceAsStream("scenarios/" + file)) {
                    if (is != null) {
                        Map<String, Object> raw = yaml.load(is);
                        BdtScenario scenario = parser.parse(raw);
                        scenarios.add(Arguments.of(scenario.getName(), scenario));
                    }
                }
            }
        } catch (IOException | URISyntaxException e) {
            throw new RuntimeException("Failed to load scenarios", e);
        }

        return scenarios.stream();
    }
}
