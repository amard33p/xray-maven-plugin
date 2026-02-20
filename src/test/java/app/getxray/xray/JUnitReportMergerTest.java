package app.getxray.xray;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JUnitReportMergerTest {

    private static final String TEST_RESOURCES = "src/test/resources/junit-merge/";

    @Test
    void testSingleFile(@TempDir Path tempDir) throws Exception {
        File inputFile = new File(TEST_RESOURCES + "single-report.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        File result = JUnitReportMerger.merge(Arrays.asList(inputFile), outputFile);

        assertEquals(inputFile, result);
    }

    @Test
    void testTwoReportsNoDuplicates(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report1-no-duplicates.xml");
        File report2 = new File(TEST_RESOURCES + "report2-no-duplicates.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        Element testsuite = (Element) doc.getElementsByTagName("testsuite").item(0);

        assertEquals("3", testsuite.getAttribute("tests"));
        assertEquals("1", testsuite.getAttribute("failures"));
        assertEquals("0", testsuite.getAttribute("errors"));
        assertEquals("0", testsuite.getAttribute("skipped"));

        NodeList testcases = doc.getElementsByTagName("testcase");
        assertEquals(3, testcases.getLength());

        String[] expectedNames = {"testA", "testB", "testC"};
        for (int i = 0; i < testcases.getLength(); i++) {
            Element testcase = (Element) testcases.item(i);
            String name = testcase.getAttribute("name");
            assertTrue(Arrays.asList(expectedNames).contains(name), "Unexpected test name: " + name);
        }
    }

    @Test
    void testRerunOverridesFailure(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report1-rerun-override-failure.xml");
        File report2 = new File(TEST_RESOURCES + "report2-rerun-override-failure.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        Element testsuite = (Element) doc.getElementsByTagName("testsuite").item(0);

        assertEquals("2", testsuite.getAttribute("tests"));
        assertEquals("0", testsuite.getAttribute("failures"));
        assertEquals("0", testsuite.getAttribute("errors"));

        NodeList testcases = doc.getElementsByTagName("testcase");
        assertEquals(2, testcases.getLength());

        Element testFailThenPass = findTestcase(testcases, "testFailThenPass");
        assertNotNull(testFailThenPass);
        NodeList failures = testFailThenPass.getElementsByTagName("failure");
        assertEquals(0, failures.getLength(), "testFailThenPass should have no failure after rerun");
    }

    @Test
    void testRerunStillFails(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report1-rerun-still-fails.xml");
        File report2 = new File(TEST_RESOURCES + "report2-rerun-still-fails.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        Element testsuite = (Element) doc.getElementsByTagName("testsuite").item(0);

        assertEquals("1", testsuite.getAttribute("tests"));
        assertEquals("1", testsuite.getAttribute("failures"));

        NodeList testcases = doc.getElementsByTagName("testcase");
        Element testPersistentFailure = (Element) testcases.item(0);
        NodeList failures = testPersistentFailure.getElementsByTagName("failure");
        assertEquals(1, failures.getLength());
        
        Element failure = (Element) failures.item(0);
        assertTrue(failure.getAttribute("message").contains("second attempt"));
    }

    @Test
    void testPreservesXrayProperties(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report1-preserve-properties.xml");
        File report2 = new File(TEST_RESOURCES + "report2-preserve-properties.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        NodeList testcases = doc.getElementsByTagName("testcase");
        Element testcase = (Element) testcases.item(0);

        NodeList propertiesLists = testcase.getElementsByTagName("properties");
        assertEquals(1, propertiesLists.getLength());

        Element properties = (Element) propertiesLists.item(0);
        NodeList propertyNodes = properties.getElementsByTagName("property");

        boolean hasTestKey = false;
        boolean hasRequirements = false;
        boolean hasTestSummary = false;

        for (int i = 0; i < propertyNodes.getLength(); i++) {
            Element property = (Element) propertyNodes.item(i);
            String name = property.getAttribute("name");
            String value = property.getAttribute("value");

            if ("test_key".equals(name) && "CALC-400".equals(value)) {
                hasTestKey = true;
            } else if ("requirements".equals(name) && "REQ-100,REQ-101".equals(value)) {
                hasRequirements = true;
            } else if ("test_summary".equals(name) && "Test with multiple properties".equals(value)) {
                hasTestSummary = true;
            }
        }

        assertTrue(hasTestKey, "test_key property should be preserved");
        assertTrue(hasRequirements, "requirements property should be preserved");
        assertTrue(hasTestSummary, "test_summary property should be preserved");
    }

    @Test
    void testPreservesNonDuplicates(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report1-no-duplicates.xml");
        File report2 = new File(TEST_RESOURCES + "report2-no-duplicates.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        NodeList testcases = doc.getElementsByTagName("testcase");
        assertEquals(3, testcases.getLength());

        Element testA = findTestcase(testcases, "testA");
        assertNotNull(testA);
        assertEquals(0, testA.getElementsByTagName("failure").getLength());

        Element testB = findTestcase(testcases, "testB");
        assertNotNull(testB);
        assertEquals(1, testB.getElementsByTagName("failure").getLength());

        Element testC = findTestcase(testcases, "testC");
        assertNotNull(testC);
        assertEquals(0, testC.getElementsByTagName("failure").getLength());
    }

    @Test
    void testCorrectSuiteCounts(@TempDir Path tempDir) throws Exception {
        File report1 = new File(TEST_RESOURCES + "report-with-error.xml");
        File report2 = new File(TEST_RESOURCES + "report-with-skipped.xml");
        File outputFile = tempDir.resolve("merged.xml").toFile();

        JUnitReportMerger.merge(Arrays.asList(report1, report2), outputFile);

        Document doc = parseXml(outputFile);
        Element testsuite = (Element) doc.getElementsByTagName("testsuite").item(0);

        assertEquals("4", testsuite.getAttribute("tests"));
        assertEquals("0", testsuite.getAttribute("failures"));
        assertEquals("1", testsuite.getAttribute("errors"));
        assertEquals("1", testsuite.getAttribute("skipped"));
    }

    @Test
    void testEmptyListThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> {
            JUnitReportMerger.merge(Arrays.asList(), new File("output.xml"));
        });
    }

    @Test
    void testNullListThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> {
            JUnitReportMerger.merge(null, new File("output.xml"));
        });
    }

    private Document parseXml(File file) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(file);
        doc.getDocumentElement().normalize();
        return doc;
    }

    private Element findTestcase(NodeList testcases, String name) {
        for (int i = 0; i < testcases.getLength(); i++) {
            Element testcase = (Element) testcases.item(i);
            if (name.equals(testcase.getAttribute("name"))) {
                return testcase;
            }
        }
        return null;
    }
}
