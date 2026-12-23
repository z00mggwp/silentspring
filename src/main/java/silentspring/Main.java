package silentspring;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class Main {
    private static final String HELP = """
            silentspring: finds @Transactional, @Async, @Cacheable, @Retryable and @PreAuthorize that do nothing

              java -jar silentspring.jar                 in a project that is compiled
              java -jar silentspring.jar app.jar         a finished program
              java -jar silentspring.jar target/classes  folders with classes

            Ends with 1 if it finds something.
            """;

    public static void main(String[] args) throws IOException {
        List<Path> paths = new ArrayList<>();
        for (String arg : args) {
            if (arg.equals("--help") || arg.equals("-h")) {
                System.out.print(HELP);
                return;
            }
            if (arg.equals("--version")) {
                System.out.println("silentspring " + Main.class.getPackage().getImplementationVersion());
                return;
            }
            if (!Files.exists(Path.of(arg))) fail("There is no " + arg);
            paths.add(Path.of(arg));
        }
        if (paths.isEmpty()) paths.addAll(compiled(Path.of("")));
        if (paths.isEmpty()) fail("No compiled classes here. Build the project first, or name a jar");

        Classes classes = new Classes();
        for (Path path : paths) classes.add(path);
        Check check = new Check(classes);
        check.run();
        for (Check.Finding one : check.findings) {
            System.out.println(one.file() + (one.line() > 0 ? ":" + one.line() : ""));
            System.out.println("  " + one.what());
            System.out.println("  " + one.why());
            System.out.println("  " + one.fix());
            System.out.println();
        }
        int count = check.seen.values().stream().mapToInt(Integer::intValue).sum();
        if (!classes.usesSpring) System.out.println("No Spring in these " + classes.own.size() + " classes");
        else if (check.findings.isEmpty()) System.out.println("Nothing silent. " + count + " annotated methods in " + classes.own.size() + " classes");
        else System.out.println(check.findings.size() + (check.findings.size() == 1 ? " place" : " places") + " where an annotation does nothing, in " + classes.own.size() + " classes");
        System.exit(check.findings.isEmpty() ? 0 : 1);
    }

    /** Where Maven, Gradle and IntelliJ put the classes, also of modules. */
    private static List<Path> compiled(Path root) throws IOException {
        try (Stream<Path> all = Files.walk(root.toAbsolutePath(), 7)) {
            return all.filter(Files::isDirectory).filter(p -> {
                String s = p.toString().replace('\\', '/');
                return s.endsWith("/target/classes") || s.matches(".*/build/classes/[a-z]+/main") || s.matches(".*/out/production/[^/]+");
            }).toList();
        }
    }

    private static void fail(String text) {
        System.err.println(text);
        System.exit(2);
    }
}
