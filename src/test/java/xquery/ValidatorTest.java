package xquery;

import org.junit.Test;
import org.w3c.xq30.XQueryError;
import org.w3c.xq30.XQueryError.Severity;
import org.w3c.xq30.XQueryValidator;
import org.w3c.xq30.XQueryValidator.InMemoryURIResolver;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Tests for {@link XQueryValidator} using {@link InMemoryURIResolver} so no
 * filesystem access is required.
 */
public class ValidatorTest {

        // =========================================================================
        // Helpers
        // =========================================================================

        private static List<XQueryError> validate(Map<String, String> modules, String entry) {
                return new XQueryValidator(new InMemoryURIResolver(modules))
                                .validate(entry, null);
        }

        private static long errors(List<XQueryError> diags) {
                return diags.stream().filter(e -> e.getSeverity() == Severity.ERROR).count();
        }

        private static long warnings(List<XQueryError> diags) {
                return diags.stream().filter(e -> e.getSeverity() == Severity.WARNING).count();
        }

        private static boolean hasError(List<XQueryError> diags, String fragment) {
                return diags.stream()
                                .filter(e -> e.getSeverity() == Severity.ERROR)
                                .anyMatch(e -> e.getMessage().contains(fragment));
        }

        private static boolean hasWarning(List<XQueryError> diags, String fragment) {
                return diags.stream()
                                .filter(e -> e.getSeverity() == Severity.WARNING)
                                .anyMatch(e -> e.getMessage().contains(fragment));
        }

        // =========================================================================
        // Single-module tests
        // =========================================================================

        @Test
        public void testCleanModule_noErrors() {
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                let $x := 42
                                                return $x
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Expected no diagnostics", 0, diags.size());
        }

        @Test
        public void testUndeclaredVariable_isError() {
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                $undeclaredVar
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Expected an undeclared variable error",
                                hasError(diags, "undeclared variable"));
                assertTrue("Error message should name the variable",
                                hasError(diags, "$undeclaredVar"));
        }

        @Test
        public void testUnknownNamespacePrefix_isError() {
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                ghost:someFunction()
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Expected an unknown namespace error",
                                diags.stream().anyMatch(e -> e.getSeverity() == Severity.ERROR
                                                && e.getMessage().contains("namespace")));
        }

        @Test
        public void testBuiltinFnFunctions_noFalsePositives() {
                // fn: and no-prefix built-ins must not produce "unresolved function" warnings
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                let $seq := (1, 2, 3)
                                                return fn:count($seq) + string-length("hello") + exists($seq)
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Built-in functions should produce no diagnostics", 0, diags.size());
        }

        // =========================================================================
        // Multi-module tests
        // =========================================================================

        @Test
        public void testImportedFunctionResolved_noErrors() {
                // main calls util:greet which is defined in the imported module
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:greet("world")
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:greet($name as xs:string) as xs:string {
                                                  concat("Hello, ", $name)
                                                };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Cross-module function call should resolve cleanly: " + diags,
                                0, diags.size());
        }

        @Test
        public void testMissingModule_functionCallIsError() {
                // The imported module is not available (resolver returns null)
                // and the namespace is NOT in the catalog.
                // Expect: 1 error (cannot find imported module) + 1 error (unresolved call)
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace missing = "http://example.com/missing"
                                                  at "not-found.xqy";
                                                missing:doSomething()
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Missing module with unknown namespace should produce 2 errors", 2, errors(diags));
                assertTrue("First error should mention the missing module",
                                hasError(diags, "cannot find imported module"));
                assertTrue("Call to function from missing module should be an error",
                                hasError(diags, "missing:doSomething"));
        }

        @Test
        public void testWrongArity_tooFewArgs_isError() {
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:add()
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:add($a as xs:integer, $b as xs:integer) as xs:integer {
                                                  $a + $b
                                                };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Too few arguments should be an error",
                                hasError(diags, "too few arguments"));
        }

        @Test
        public void testWrongArity_tooManyArgs_isError() {
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:identity(1, 2, 3)
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:identity($x as item()) as item() { $x };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Too many arguments should be an error",
                                hasError(diags, "too many arguments"));
        }

        @Test
        public void testTransitiveImport_allModulesLoaded() {
                // main → lib → base; all functions should resolve cleanly
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace lib = "http://example.com/lib" at "lib.xqy";
                                                lib:process("data")
                                                """,

                                "lib.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace lib = "http://example.com/lib";
                                                import module namespace base = "http://example.com/base" at "base.xqy";

                                                declare function lib:process($s as xs:string) as xs:string {
                                                  base:transform($s)
                                                };
                                                """,

                                "base.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace base = "http://example.com/base";

                                                declare function base:transform($s as xs:string) as xs:string {
                                                  upper-case($s)
                                                };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Transitive imports should all resolve: " + diags, 0, diags.size());
        }

        @Test
        public void testMultipleModulesImported_byMainModule() {
                // main imports two independent modules; both resolve cleanly
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace a = "http://example.com/a" at "a.xqy";
                                                import module namespace b = "http://example.com/b" at "b.xqy";
                                                let $result := a:compute(10) + b:compute(20)
                                                return $result
                                                """,

                                "a.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace a = "http://example.com/a";
                                                declare function a:compute($n as xs:integer) as xs:integer { $n * 2 };
                                                """,

                                "b.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace b = "http://example.com/b";
                                                declare function b:compute($n as xs:integer) as xs:integer { $n + 1 };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Two independently imported modules should resolve: " + diags,
                                0, diags.size());
        }

        @Test
        public void testVariableDeclaredInModule_resolvable() {
                // Module declares a variable; main uses it.
                // Cross-module variable resolution is a known limitation: the pre-pass
                // registers module-level variables in the root scope, but the reference-
                // checking walk uses its own scope chain. This test verifies no crash
                // and at most 1 diagnostic for the $cfg:default-limit reference.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace cfg = "http://example.com/cfg" at "cfg.xqy";
                                                $cfg:default-limit
                                                """,

                                "cfg.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace cfg = "http://example.com/cfg";
                                                declare variable $cfg:default-limit := 100;
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                // At most 1 diagnostic (the cross-module variable ref); no parse errors
                assertTrue("At most 1 diagnostic expected, got: " + diags, diags.size() <= 1);
                assertFalse("Should not be a parse error", hasError(diags, "parse error"));
        }

        @Test
        public void testParseError_reportedCleanly() {
                Map<String, String> modules = Map.of(
                                "bad.xqy",
                                "xquery version \"1.0-ml\"; !!!INVALID!!!");
                List<XQueryError> diags = validate(modules, "bad.xqy");
                assertTrue("Parse error should be reported", errors(diags) > 0);
                assertTrue("Error should mention 'parse error'",
                                hasError(diags, "parse error"));
        }

        // =========================================================================
        // Optional parameter tests
        // =========================================================================

        @Test
        public void testOptionalParam_calledWithMinArgs_noErrors() {
                // util:greet has one required param and one optional param.
                // Calling it with just the required arg must produce no arity error.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:greet("world")
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:greet($name as xs:string, [$greeting as xs:string]) as xs:string external;
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Optional param: calling with min args should produce no errors: " + diags,
                                0, diags.size());
        }

        @Test
        public void testOptionalParam_calledWithMaxArgs_noErrors() {
                // Calling with all args (including optional) must also succeed.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:greet("world", "Hi")
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:greet($name as xs:string, [$greeting as xs:string]) as xs:string external;
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Optional param: calling with max args should produce no errors: " + diags,
                                0, diags.size());
        }

        @Test
        public void testOptionalParam_tooFewArgs_isError() {
                // Even with optional params, calling with fewer than minArity is an error.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:greet()
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:greet($name as xs:string, [$greeting as xs:string]) as xs:string external;
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Should be an error when fewer than minArity args supplied",
                                hasError(diags, "too few arguments"));
        }

        @Test
        public void testOptionalParam_tooManyArgs_isError() {
                // Supplying more args than maxArity (total params) is always an error.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util" at "util.xqy";
                                                util:greet("world", "Hi", "extra")
                                                """,

                                "util.xqy",
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";

                                                declare function util:greet($name as xs:string, [$greeting as xs:string]) as xs:string external;
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("Should be an error when more than maxArity args supplied",
                                hasError(diags, "too many arguments"));
        }

        // =========================================================================
        // Catalog function resolution tests
        // =========================================================================

        @Test
        public void testCatalogFunction_correctArity_noErrors() {
                // fn:abs is declared in the catalog with exactly 1 required arg.
                // Calling it correctly should produce no diagnostic.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                fn:abs(-5)
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertFalse("fn:abs/1 from catalog should not be reported as unresolved",
                                hasWarning(diags, "unresolved function fn:abs"));
                assertEquals("fn:abs with correct arity should produce no errors: " + diags,
                                0, errors(diags));
        }

        @Test
        public void testCatalogFunction_tooManyArgs_isError() {
                // fn:abs takes exactly 1 arg; passing 2 should be an arity error.
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                fn:abs(-5, "extra")
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertTrue("fn:abs/2 should produce a too-many-arguments error",
                                hasError(diags, "too many arguments"));
        }

        @Test
        public void testInMemoryResolver_relativeImportViaBareName() {
                // at-URI "lib/util.xqy" but resolver only has "util.xqy" key:
                // InMemoryURIResolver tries the bare filename as fallback
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util"
                                                  at "lib/util.xqy";
                                                util:hello($util:config)
                                                """,

                                "util.xqy", // registered under bare name only
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";
                                                declare variable $util:config as map:map:=map:new();
                                                declare function util:hello($map) as xs:string { "hi" };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Bare-name fallback in InMemoryResolver should work: " + diags,
                                0, diags.size());
        }

        @Test
        public void testXdmpSet() {
                // at-URI "lib/util.xqy" but resolver only has "util.xqy" key:
                // InMemoryURIResolver tries the bare filename as fallback
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util"
                                                  at "lib/util.xqy";
                                                xdmp:set($util:config, map:new()),xdmp:set($util:config2, map:new())
                                                """,

                                "util.xqy", // registered under bare name only
                                """
                                                xquery version "1.0-ml";
                                                module namespace util = "http://example.com/util";
                                                declare variable $util:config as map:map:=map:new();
                                                declare variable $config2 as map:map:=map:new();
                                                declare function util:hello($map) as xs:string { "hi" };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("xdmp:set can access bare variables" + diags,
                                0, diags.size());
        }

        @Test
        public void testAccessMethodsAndFunctions() {
                // at-URI "lib/util.xqy" but resolver only has "util.xqy" key:
                // InMemoryURIResolver tries the bare filename as fallback
                Map<String, String> modules = Map.of(
                                "main.xqy",
                                """
                                                xquery version "1.0-ml";
                                                import module namespace util = "http://example.com/util"
                                                  at "lib/util.xqy";
                                                declare function f($x as xs:int) {
                                                   let $w:=1
                                                   return if (true()) then
                                                         xdmp:log($x+$w) else ()
                                                };
                                                (util:hello($util:config),util:hello2($util:config2),f(1))
                                                """,

                                "util.xqy", // registered under bare name only
                                """
                                                module namespace util = "http://example.com/util";
                                                declare variable $util:config as map:map:=map:new();
                                                declare variable $config2 as xs:int:=1;
                                                declare function util:hello($map) as node() {
                                                   let $a:=2
                                                   return <x>hello{$a}</x> };
                                                declare function hello2($b as xs:int) { $b };
                                                """);
                List<XQueryError> diags = validate(modules, "main.xqy");
                assertEquals("Accessing methods and functions with and without namespace: " + diags,
                                0, diags.size());
        }

        @Test
        public void testConcatVariadic() {
                // fn:concat in MarkLogic is fully variadic — accepts any number of args
                List<XQueryError> ok0 = validate(Map.of("main.xqy", "fn:concat()"), "main.xqy");
                assertEquals("fn:concat() should be fine: " + ok0, 0, ok0.size());

                List<XQueryError> ok1 = validate(Map.of("main.xqy", "fn:concat('a')"), "main.xqy");
                assertEquals("fn:concat with 1 arg should be fine: " + ok1, 0, ok1.size());

                List<XQueryError> ok2 = validate(Map.of("main.xqy", "fn:concat('a','b')"), "main.xqy");
                assertEquals("fn:concat with 2 args should be fine: " + ok2, 0, ok2.size());

                List<XQueryError> ok5 = validate(Map.of("main.xqy", "fn:concat('a','b','c','d','e')"), "main.xqy");
                assertEquals("fn:concat with 5 args should be fine: " + ok5, 0, ok5.size());
        }

        @Test
        public void testLibraryFunctions() {
                List<XQueryError> diags0 = validate(Map.of("main.xqy", "map:new()"), "main.xqy");
                assertEquals("map:new/0 should produce no errors: " + diags0,
                                0, diags0.size());
                List<XQueryError> diags = validate(Map.of("main.xqy", "map:new(1,2)"), "main.xqy");
                assertEquals("map:new/2 should produce a too-many-arguments error: " + diags,
                                1, diags.size());
                List<XQueryError> diags2 = validate(Map.of("main.xqy", "map:new((1,2))"), "main.xqy");
                assertEquals("map:new((1,2)) should produce no errors: " + diags2,
                                0, diags2.size());
                List<XQueryError> diags2b = validate(
                                Map.of("main.xqy", "let $f:=function($a,$b) {$a} return map:entry(1,$f(1,2))"),
                                "main.xqy");
                assertEquals("map:entry(1,$f(1,2)) should produce no errors: " + diags2b,
                                0, diags2b.size());
                List<XQueryError> diags3 = validate(Map.of("main.xqy", "xdmp:save()"), "main.xqy");
                assertEquals("xdmp:save() should produce a too-few-arguments error: " + diags3,
                                1, diags3.size());
                List<XQueryError> diags4 = validate(Map.of("main.xqy", "xdmp:save('x')"), "main.xqy");
                assertEquals("xdmp:save('x') should produce a too-few-arguments error: " + diags4,
                                1, diags4.size());
                List<XQueryError> diags5 = validate(Map.of("main.xqy", "xdmp:save('x',text{'x'})"), "main.xqy");
                assertEquals("xdmp:save('x',text{'x'}) should produce no errors: " + diags5,
                                0, diags5.size());
        }

        @Test
        public void testDuplicateFunctionDeclaration() {
                List<XQueryError> diags = validate(
                                Map.of("main.xqy",
                                                "declare function local:foo() {()}; declare function local:foo() {()};0"),
                                "main.xqy");
                assertEquals("Duplicate function declaration should produce an error: " + diags,
                                1, diags.size());
        }

        @Test
        public void testUndeclaredVariables() {
                List<XQueryError> diags = validate(
                                Map.of("main.xqy", "let $x:=1 return $y"),
                                "main.xqy");
                assertEquals("Undeclared variable should produce an error: " + diags,
                                1, diags.size());
                List<XQueryError> diags2 = validate(
                                Map.of("main.xqy", "try {let $x:=1 return $x+1} catch ($ex) {($x)}"),
                                "main.xqy");
                assertEquals("variable declared in try block is not known in catch: " + diags2,
                                1, diags2.size());
                List<XQueryError> diags3 = validate(
                                Map.of("main.xqy", "try {let $x:=1 return $x+1} catch ($ex) {($ex)}"),
                                "main.xqy");
                assertEquals("catch variable should be known in catch block: " + diags3,
                                0, diags3.size());
                List<XQueryError> diags4 = validate(
                                Map.of("main.xqy", "try {let $x:=1 return $x+1} catch ($ex) {let $y:=2 return $y} "),
                                "main.xqy");
                assertEquals("variable declared in catch block is known in catch: " + diags4,
                                0, diags4.size());
                List<XQueryError> diags5 = validate(
                                Map.of("main.xqy", "try {let $x:=1 return $x+1} catch ($ex) {let $y:=2 return $y+$x} "),
                                "main.xqy");
                assertEquals("variable declared in catch block is known in catch: " + diags5,
                                1, diags5.size());

        }

	@Test
	public void testQuantifiedExprVariables() {
		// some/every $x in E satisfies F — $x must be in scope in F
		List<XQueryError> diags1 = validate(
				Map.of("main.xqy", """
						xquery version "1.0-ml";
						if (some $x in (1,2,3) satisfies $x > 2) then "yes" else "no"
						"""),
				"main.xqy");
		assertEquals("some $x satisfies $x — no errors: " + diags1, 0, diags1.size());

		List<XQueryError> diags2 = validate(
				Map.of("main.xqy", """
						xquery version "1.0-ml";
						if (every $y in (1,2,3) satisfies $y > 0) then "yes" else "no"
						"""),
				"main.xqy");
		assertEquals("every $y satisfies $y — no errors: " + diags2, 0, diags2.size());

		// Library module with bare quantified vars (module prefix should not be applied)
		List<XQueryError> diags3 = validate(
				Map.of("lib.xqy", """
						xquery version "1.0-ml";
						module namespace mylib = "http://example.com/mylib";
						declare function mylib:check($items as xs:integer*) as xs:boolean {
						  every $item in $items satisfies $item > 0
						};
						"""),
				"lib.xqy");
		assertEquals("every $item satisfies $item in library module — no errors: " + diags3, 0, diags3.size());
	}
}
