package xquery;

import org.junit.Test;
import org.w3c.xq30.Main;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Unit tests for the {@code --deps} dependency-tree feature via
 * {@link Main#main}.
 *
 * <p>Rather than invoking the CLI sub-dispatcher directly, we call the private
 * {@code depsTree(String, Path)} method via reflection so that the tests stay
 * hermetic (temporary files on disk, no {@code System.exit}).
 */
public class DepsTreeTest {

    // =========================================================================
    // Helpers
    // =========================================================================

    /** Write a set of in-memory modules to a temp directory and return the root. */
    private static Path writeModules(Map<String, String> modules) throws Exception {
        Path root = Files.createTempDirectory("xq-deps-test");
        root.toFile().deleteOnExit();
        for (var entry : modules.entrySet()) {
            Path file = root.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
            file.toFile().deleteOnExit();
        }
        return root;
    }

    /**
     * Invoke the private {@code depsTree(String, Path)} method and return its
     * stdout as a string.
     */
    private static String runDepsTree(Path entryFile, Path root) throws Exception {
        Method m = Main.class.getDeclaredMethod("depsTree", String.class, Path.class);
        m.setAccessible(true);

        PrintStream origOut = System.out;
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buf));
        try {
            m.invoke(null, entryFile.toAbsolutePath().toString(), root);
        } finally {
            System.setOut(origOut);
        }
        return buf.toString();
    }

    // =========================================================================
    // Tests
    // =========================================================================

    @Test
    public void testSimpleLinearChain() throws Exception {
        // a.xqy → b.xqy → c.xqy (no cycles)
        Path root = writeModules(Map.of(
                "a.xqy", """
                        xquery version "1.0-ml";
                        import module namespace b = "ns:b" at "b.xqy";
                        b:hello()
                        """,
                "b.xqy", """
                        xquery version "1.0-ml";
                        module namespace b = "ns:b";
                        import module namespace c = "ns:c" at "c.xqy";
                        declare function b:hello() { c:world() };
                        """,
                "c.xqy", """
                        xquery version "1.0-ml";
                        module namespace c = "ns:c";
                        declare function c:world() { "world" };
                        """
        ));

        String out = runDepsTree(root.resolve("a.xqy"), root);
        // Root entry
        assertTrue("should contain a.xqy", out.contains("a.xqy"));
        // First-level dep
        assertTrue("should contain b.xqy under root", out.contains("── b.xqy"));
        // Second-level dep
        assertTrue("should contain c.xqy", out.contains("── c.xqy"));
        // No spurious annotations
        assertFalse("no circular", out.contains("[circular]"));
        assertFalse("no not found", out.contains("[not found]"));
        assertFalse("no already shown", out.contains("[already shown]"));
    }

    @Test
    public void testCircularDependency() throws Exception {
        // a.xqy → b.xqy → a.xqy  (circular)
        Path root = writeModules(Map.of(
                "a.xqy", """
                        xquery version "1.0-ml";
                        import module namespace b = "ns:b" at "b.xqy";
                        b:go()
                        """,
                "b.xqy", """
                        xquery version "1.0-ml";
                        module namespace b = "ns:b";
                        import module namespace a = "ns:a" at "a.xqy";
                        declare function b:go() { a:start() };
                        """
        ));

        String out = runDepsTree(root.resolve("a.xqy"), root);
        assertTrue("should flag circular import", out.contains("[circular]"));
        // The circular reference should name a.xqy
        assertTrue("circular ref should mention a.xqy", out.contains("a.xqy") && out.contains("[circular]"));
    }

    @Test
    public void testAlreadyShownSharedDependency() throws Exception {
        // a.xqy → b.xqy → common.xqy
        // a.xqy → c.xqy → common.xqy  (common shown only once, second is [already shown])
        Path root = writeModules(Map.of(
                "a.xqy", """
                        xquery version "1.0-ml";
                        import module namespace b = "ns:b" at "b.xqy";
                        import module namespace c = "ns:c" at "c.xqy";
                        1
                        """,
                "b.xqy", """
                        xquery version "1.0-ml";
                        module namespace b = "ns:b";
                        import module namespace common = "ns:common" at "common.xqy";
                        declare function b:f() { common:g() };
                        """,
                "c.xqy", """
                        xquery version "1.0-ml";
                        module namespace c = "ns:c";
                        import module namespace common = "ns:common" at "common.xqy";
                        declare function c:f() { common:g() };
                        """,
                "common.xqy", """
                        xquery version "1.0-ml";
                        module namespace common = "ns:common";
                        declare function common:g() { 42 };
                        """
        ));

        String out = runDepsTree(root.resolve("a.xqy"), root);
        assertTrue("common.xqy should appear", out.contains("common.xqy"));
        assertTrue("second occurrence should be [already shown]", out.contains("[already shown]"));
        // Should appear exactly once without [already shown], and once with
        long unexpanded = out.lines()
                .filter(l -> l.contains("common.xqy") && !l.contains("[already shown]"))
                .count();
        assertEquals("common.xqy expanded exactly once", 1, unexpanded);
    }

    @Test
    public void testMissingModuleMarkedNotFound() throws Exception {
        // a.xqy → missing.xqy (does not exist on disk)
        Path root = writeModules(Map.of(
                "a.xqy", """
                        xquery version "1.0-ml";
                        import module namespace m = "ns:m" at "missing.xqy";
                        1
                        """
        ));

        String out = runDepsTree(root.resolve("a.xqy"), root);
        assertTrue("missing module should be [not found]", out.contains("[not found]"));
        assertTrue("should mention the missing href", out.contains("missing.xqy"));
    }

    @Test
    public void testCatalogModuleMarkedCatalog() throws Exception {
        // a.xqy imports a module whose namespace URI is in the built-in catalog
        // (sem = http://marklogic.com/semantics) but whose on-disk file doesn't exist.
        // The deps tree should show [catalog] rather than [not found].
        Path root = writeModules(Map.of(
                "a.xqy", """
                        xquery version "1.0-ml";
                        import module namespace sem = "http://marklogic.com/semantics"
                            at "/MarkLogic/semantics.xqy";
                        sem:sparql("SELECT * WHERE { ?s ?p ?o }")
                        """
        ));

        String out = runDepsTree(root.resolve("a.xqy"), root);
        assertTrue("catalog module should show [catalog]", out.contains("[catalog]"));
        assertFalse("catalog module should NOT show [not found]", out.contains("[not found]"));
    }
}
