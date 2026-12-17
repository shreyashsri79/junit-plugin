package hudson.tasks.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackageResultTest {

    /**
     * Names chosen to trip up lookups that search an id for the parent's name: case names containing their class
     * name, class names containing their package name, siblings whose names are slices of others, duplicate names
     * that get uniquified, names with characters that are not URL-safe, and the default package.
     */
    private static final String REPORT = """
            <testsuites>
              <testsuite name="com.example.LoginTest" tests="4">
                <testcase classname="com.example.LoginTest" name="testLoginTestFailure"/>
                <testcase classname="com.example.LoginTest" name="ailure"/>
                <testcase classname="com.example.LoginTest" name="LoginTest"/>
                <testcase classname="com.example.LoginTest" name="testLoginTestFailure"/>
              </testsuite>
              <testsuite name="ui.BuildTest" tests="1">
                <testcase classname="ui.BuildTest" name="testRender"/>
              </testsuite>
              <testsuite name="ui.dTest" tests="1">
                <testcase classname="ui.dTest" name="testRender"/>
              </testsuite>
              <testsuite name="ui.ui" tests="1">
                <testcase classname="ui.ui" name="ui"/>
              </testsuite>
              <testsuite name="io.FooTest" tests="2">
                <testcase classname="io.FooTest" name="testValidation"/>
                <testcase classname="io.FooTest" name="test[path/with/slashes]"/>
              </testsuite>
              <testsuite name="RootTest" tests="1">
                <testcase classname="RootTest" name="testRootTest"/>
              </testsuite>
            </testsuites>
            """;

    @TempDir
    private File tmp;

    private TestResult parse() throws Exception {
        return parse(REPORT);
    }

    private TestResult parse(String xml) throws Exception {
        File report = File.createTempFile("TEST-report-", ".xml", tmp);
        Files.writeString(report.toPath(), xml, StandardCharsets.UTF_8);
        TestResult result = new TestResult();
        result.parse(report, null);
        result.tally();
        return result;
    }

    @Test
    void literalNameAvoidsAnAlreadyGeneratedSuffix() throws Exception {
        assertSafeNamesAndLookup("a_b", "a b", "a_b_2", List.of("a_b", "a_b_2", "a_b_2_2"));
    }

    @Test
    void generatedSuffixSkipsAnAlreadyTakenLiteralName() throws Exception {
        assertSafeNamesAndLookup("a_b_2", "a_b", "a b", List.of("a_b_2", "a_b", "a_b_3"));
    }

    private void assertSafeNamesAndLookup(String first, String second, String third, List<String> expected)
            throws Exception {
        TestResult result = parse("""
                <testsuite name="com.example.NameTest" tests="3">
                  <testcase classname="com.example.NameTest" name="%s"/>
                  <testcase classname="com.example.NameTest" name="%s"/>
                  <testcase classname="com.example.NameTest" name="%s"/>
                </testsuite>
                """.formatted(first, second, third));
        // Assign safe names in report order before any lookup can trigger getSafeName on other cases.
        List<CaseResult> cases = result.getSuites().iterator().next().getCases();
        assertEquals(expected, cases.stream().map(CaseResult::getSafeName).toList());
        for (CaseResult tc : cases) {
            assertSame(tc, result.findCorrespondingResult(tc.getId()), tc.getId());
        }
    }

    @Test
    void everyResultIsFoundByItsOwnId() throws Exception {
        TestResult result = parse();
        assertEveryResultIsFoundByItsOwnId(result, 10);
        assertNotNull(
                result.byPackage("com.example").getClassResult("LoginTest").getCaseResult("testLoginTestFailure_2"));
        assertNotNull(result.byPackage("io").getClassResult("FooTest").getCaseResult("test_path_with_slashes_"));
        assertNotNull(result.byPackage("(root)"));
    }

    @Test
    void keepsClassesAndPackagesWithCollidingSafeNamesSeparate() throws Exception {
        TestResult result = parse("""
                <testsuite name="collisions" tests="4">
                  <testcase classname="p.Foo#1" name="testOne"/>
                  <testcase classname="p.Foo_1" name="testTwo"/>
                  <testcase classname="q#r.Bar" name="testThree"/>
                  <testcase classname="q_r.Bar" name="testFour"/>
                </testsuite>
                """);

        assertEquals(3, result.getChildren().size());
        PackageResult p = result.byPackage("p");
        assertEquals(2, p.getTotalCount());
        assertEquals(2, p.getChildren().size());
        ClassResult firstClass = p.getClassResult("Foo_1");
        ClassResult secondClass = p.getClassResult("Foo_1_2");
        assertEquals("Foo#1", firstClass.getName());
        assertEquals("Foo_1", secondClass.getName());
        assertEquals(1, firstClass.getTotalCount());
        assertEquals(1, secondClass.getTotalCount());

        PackageResult firstPackage = result.byPackage("q_r");
        PackageResult secondPackage = result.byPackage("q_r_2");
        assertEquals("q#r", firstPackage.getName());
        assertEquals("q_r", secondPackage.getName());
        assertEquals(1, firstPackage.getTotalCount());
        assertEquals(1, secondPackage.getTotalCount());

        // Read the suffixed names first to check that lookup order cannot change the URLs.
        assertEquals("Foo_1_2", secondClass.getSafeName());
        assertEquals("q_r_2", secondPackage.getSafeName());
        assertEveryResultIsFoundByItsOwnId(result, 4);
    }

    private static void assertEveryResultIsFoundByItsOwnId(TestResult result, int expectedCases) {
        assertEquals(expectedCases, result.getTotalCount());
        int cases = 0;
        for (PackageResult pkg : result.getChildren()) {
            assertSame(pkg, result.findCorrespondingResult(pkg.getId()), pkg.getId());
            for (ClassResult cls : pkg.getChildren()) {
                assertSame(cls, result.findCorrespondingResult(cls.getId()), cls.getId());
                for (CaseResult tc : cls.getChildren()) {
                    assertSame(tc, result.findCorrespondingResult(tc.getId()), tc.getId());
                    cases++;
                }
            }
        }
        assertEquals(expectedCases, cases);
    }

    @Test
    void findsClassByName() throws Exception {
        PackageResult ui = parse().byPackage("ui");
        assertSame(ui.getClassResult("BuildTest"), ui.findCorrespondingResult("BuildTest"));
        assertSame(ui.getClassResult("BuildTest"), ui.findCorrespondingResult("BuildTest/"));
        assertSame(ui.getClassResult("ui"), ui.findCorrespondingResult("ui"));
    }

    @Test
    void findsCaseByClassAndCaseName() throws Exception {
        PackageResult ui = parse().byPackage("ui");
        CaseResult render = ui.getClassResult("BuildTest").getCaseResult("testRender");
        assertNotNull(render);
        assertSame(render, ui.findCorrespondingResult("BuildTest/testRender"));
    }

    @Test
    void missingClassIsNotFound() throws Exception {
        PackageResult ui = parse().byPackage("ui");
        assertNull(ui.findCorrespondingResult("MissingTest"));
        assertNull(ui.findCorrespondingResult("MissingTest/testRender"));
        // cutting everything up to the package name "ui" out of "QuidTest" leaves "dTest", which exists
        assertNull(ui.findCorrespondingResult("QuidTest/testRender"));
    }

    @Test
    void missingCaseIsNotFound() throws Exception {
        PackageResult example = parse().byPackage("com.example");
        assertNull(example.findCorrespondingResult("LoginTest/testMissing"));
        // cutting everything up to the class name out of "testLoginTestXailure" leaves "ailure", which exists
        assertNull(example.findCorrespondingResult("LoginTest/testLoginTestXailure"));
    }

    @Test
    void doesNotStripPrefixes() throws Exception {
        PackageResult ui = parse().byPackage("ui");
        assertNull(ui.findCorrespondingResult("junit/ui/BuildTest/testRender"));
        assertNull(ui.findCorrespondingResult("ui/BuildTest/testRender"));
    }
}
