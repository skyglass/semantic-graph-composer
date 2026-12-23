package net.skycomposer.semanticgraph.coveragemap;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Selects the test classes through the gateway, and whether the demo runs, that a change can affect: by the coverage
 * map a full run recorded, and everything whenever it is unsure (ADR-49). Unit tests always run and are not selected.
 */
public final class AffectedTests {
    static final String GATEWAY_TESTS = "semantic-graph-gateway-it/";
    static final String DEMO = "semantic-graph-demo/";
    private static final List<String> TEST_KITS = List.of("semantic-graph-test-gateway/", "semantic-graph-test/src/main/",
            "semantic-graph-coverage-map/");
    private static final Pattern MAIN_CLASS = Pattern.compile("^([a-z0-9-]+)/src/main/java/(.+)\\.java$");
    private static final Pattern GATEWAY_TEST = Pattern.compile("^" + GATEWAY_TESTS + "src/test/java/(.+)/([A-Za-z0-9_]+)\\.java$");
    private static final Pattern SELECTED_DIRECTORY = Pattern.compile("@SelectDirectories\\(\"\\.\\./([^\"]+)\"\\)");

    /**
     * What one test class ran in the last full run.
     *
     * @param seconds how long it ran
     * @param classes the library classes it ran
     */
    record Coverage(double seconds, Set<String> classes) {
    }

    /**
     * The selection.
     *
     * @param everything whether everything runs
     * @param reason     why everything runs, or empty
     * @param chosen     the test classes through the gateway that run
     * @param demo       whether the demo runs
     * @param skipped    the test classes through the gateway, and the demo's, that do not run
     * @param saved      the seconds the skipped classes took in the last full run
     */
    record Selection(boolean everything, String reason, Set<String> chosen, boolean demo, Set<String> skipped,
            double saved) {
        static Selection all(final String reason) {
            return new Selection(true, reason, Set.of(), true, Set.of(), 0);
        }
    }

    private AffectedTests() {
    }

    /**
     * @param changed  the changed files, relative to the project
     * @param gateway  the coverage of each test class through the gateway, by its fully qualified name
     * @param demo     the coverage of each test class of the demo
     * @param suites   the directories of scenarios each suite through the gateway runs, by its fully qualified name
     * @return the selection
     */
    // [impl -> dsn~select-the-tests-through-the-gateway-by-recorded-coverage~1]
    static Selection select(final List<String> changed, final Map<String, Coverage> gateway,
            final Map<String, Coverage> demo, final Map<String, List<String>> suites) {
        if (gateway.isEmpty()) {
            return Selection.all("no coverage map");
        }
        final Set<String> chosen = new TreeSet<>();
        boolean runDemo = false;
        for (final String path : changed) {
            if (path.startsWith(DEMO)) {
                runDemo = true;
                continue;
            }
            if (path.endsWith(".feature")) {
                suites.forEach((suite, directories) -> {
                    if (directories.stream().anyMatch(directory -> path.startsWith(directory + "/"))) {
                        chosen.add(suite);
                    }
                });
                continue;
            }
            if (path.endsWith(".md") || path.startsWith("doc/") || path.startsWith(".claude/")) {
                continue;
            }
            if (TEST_KITS.stream().anyMatch(path::startsWith)) {
                return Selection.all("a test kit changed: " + path);
            }
            final Matcher gatewayTest = GATEWAY_TEST.matcher(path);
            if (gatewayTest.matches()) {
                final String pack = gatewayTest.group(1).replace('/', '.');
                final String name = pack + "." + gatewayTest.group(2);
                final Set<String> suite = gatewayTest.group(2).endsWith("IT") ? Set.of(name)
                        : new TreeSet<>(gateway.keySet().stream().filter(test -> test.startsWith(pack + ".")
                                && test.lastIndexOf('.') == pack.length()).toList());
                if (suite.isEmpty()) {
                    return Selection.all("a test class of no suite changed: " + path);
                }
                chosen.addAll(suite);
                continue;
            }
            if (path.startsWith(GATEWAY_TESTS)) {
                return Selection.all("a file of the tests through the gateway changed: " + path);
            }
            final Matcher main = MAIN_CLASS.matcher(path);
            if (main.matches()) {
                final String type = main.group(2).replace('/', '.');
                final Set<String> gatewayTests = running(gateway, type);
                final Set<String> demoTests = running(demo, type);
                if (gatewayTests.isEmpty() && demoTests.isEmpty()) {
                    return Selection.all("no test through the gateway is known to run " + type);
                }
                chosen.addAll(gatewayTests);
                runDemo |= !demoTests.isEmpty();
                continue;
            }
            if (path.matches("^[a-z0-9-]+/src/test/.*") && !path.startsWith(GATEWAY_TESTS)) {
                continue;
            }
            return Selection.all("a file outside the selection changed: " + path);
        }
        final Set<String> skipped = new TreeSet<>(gateway.keySet());
        skipped.removeAll(chosen);
        double saved = skipped.stream().mapToDouble(test -> gateway.get(test).seconds()).sum();
        if (!runDemo) {
            skipped.addAll(demo.keySet());
            saved += demo.values().stream().mapToDouble(Coverage::seconds).sum();
        }
        return new Selection(false, "", chosen, runDemo, skipped, saved);
    }

    private static Set<String> running(final Map<String, Coverage> map, final String type) {
        final Set<String> tests = new TreeSet<>();
        map.forEach((test, coverage) -> {
            if (coverage.classes().stream().anyMatch(name -> name.equals(type) || name.startsWith(type + "$"))) {
                tests.add(test);
            }
        });
        return tests;
    }

    /**
     * @param directory a directory of the map, one file per test class
     * @return the coverage of each test class; empty when the directory does not exist
     */
    static Map<String, Coverage> read(final Path directory) throws IOException {
        final Map<String, Coverage> map = new LinkedHashMap<>();
        if (!Files.isDirectory(directory)) {
            return map;
        }
        try (Stream<Path> files = Files.list(directory)) {
            for (final Path file : files.filter(path -> path.toString().endsWith(".tsv")).sorted().toList()) {
                final String[] fields = Files.readString(file).replace("\n", "").split("\t", -1);
                map.put(fields[0], new Coverage(Double.parseDouble(fields[1]), fields[2].isEmpty() ? Set.of()
                        : new TreeSet<>(List.of(fields[2].split(",")))));
            }
        }
        return map;
    }

    /**
     * @param root the project
     * @return the directories of scenarios of each suite through the gateway, relative to the project
     */
    static Map<String, List<String>> suites(final Path root) throws IOException {
        final Map<String, List<String>> suites = new LinkedHashMap<>();
        final Path sources = root.resolve(GATEWAY_TESTS + "src/test/java");
        try (Stream<Path> files = Files.walk(sources)) {
            for (final Path file : files.filter(path -> path.toString().endsWith("IT.java")).toList()) {
                final List<String> directories = new ArrayList<>();
                final Matcher selected = SELECTED_DIRECTORY.matcher(Files.readString(file));
                while (selected.find()) {
                    directories.add(selected.group(1));
                }
                if (!directories.isEmpty()) {
                    final String name = sources.relativize(file).toString().replace('/', '.');
                    suites.put(name.substring(0, name.length() - ".java".length()), directories);
                }
            }
        }
        return suites;
    }

    /**
     * Reads the changed files from standard input and prints the selection for {@code scripts/local-ci.sh}.
     *
     * @param arguments the project and the directory of the coverage map
     */
    public static void main(final String[] arguments) throws IOException {
        final Path root = Path.of(arguments[0]);
        final Path map = Path.of(arguments[1]);
        final List<String> changed;
        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            changed = input.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        }
        final Selection selection = select(changed, read(map.resolve("gateway")), read(map.resolve("demo")),
                suites(root));
        final StringBuilder out = new StringBuilder();
        if (selection.everything()) {
            out.append("everything\t").append(selection.reason()).append('\n');
        } else {
            out.append("it.test\t").append(String.join(",", selection.chosen().stream()
                    .map(name -> name.substring(name.lastIndexOf('.') + 1)).toList())).append('\n');
            out.append("demo\t").append(selection.demo()).append('\n');
            selection.chosen().forEach(name -> out.append("chosen\t").append(name).append('\n'));
            selection.skipped().forEach(name -> out.append("skipped\t").append(name).append('\n'));
            out.append("saved\t").append(String.format(Locale.ROOT, "%.0f", selection.saved())).append('\n');
        }
        System.out.print(out);
    }
}
