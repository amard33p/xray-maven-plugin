package app.getxray.xray;

import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.*;

public class JUnitReportAnalyzer {

    public static class ReportSummary {
        public final int totalTestcases;
        public final int passed;
        public final int failures;
        public final int errors;
        public final int skipped;
        public final int annotatedTests;
        public final List<String> testKeys;
        public final List<String> testNames;

        public ReportSummary(int totalTestcases, int passed, int failures, int errors, int skipped,
                             int annotatedTests, List<String> testKeys, List<String> testNames) {
            this.totalTestcases = totalTestcases;
            this.passed = passed;
            this.failures = failures;
            this.errors = errors;
            this.skipped = skipped;
            this.annotatedTests = annotatedTests;
            this.testKeys = testKeys;
            this.testNames = testNames;
        }
    }

    public static class MergeAnalysis {
        public final int totalFilesFound;
        public final int totalTestcasesAcrossFiles;
        public final int uniqueTestcases;
        public final int duplicateTestcases;
        public final Set<String> duplicateTestNames;
        public final List<FileAnalysis> fileAnalyses;

        public MergeAnalysis(int totalFilesFound, int totalTestcasesAcrossFiles, int uniqueTestcases,
                             int duplicateTestcases, Set<String> duplicateTestNames,
                             List<FileAnalysis> fileAnalyses) {
            this.totalFilesFound = totalFilesFound;
            this.totalTestcasesAcrossFiles = totalTestcasesAcrossFiles;
            this.uniqueTestcases = uniqueTestcases;
            this.duplicateTestcases = duplicateTestcases;
            this.duplicateTestNames = duplicateTestNames;
            this.fileAnalyses = fileAnalyses;
        }
    }

    public static class FileAnalysis {
        public final String fileName;
        public final int testcaseCount;
        public final int annotatedCount;
        public final List<String> testKeys;

        public FileAnalysis(String fileName, int testcaseCount, int annotatedCount, List<String> testKeys) {
            this.fileName = fileName;
            this.testcaseCount = testcaseCount;
            this.annotatedCount = annotatedCount;
            this.testKeys = testKeys;
        }
    }

    public static ReportSummary analyzeReport(File reportFile) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(reportFile);
        doc.getDocumentElement().normalize();

        NodeList testcases = doc.getElementsByTagName("testcase");
        int total = testcases.getLength();
        int failures = 0;
        int errors = 0;
        int skipped = 0;
        int annotated = 0;
        List<String> testKeys = new ArrayList<>();
        List<String> testNames = new ArrayList<>();

        for (int i = 0; i < testcases.getLength(); i++) {
            Element testcase = (Element) testcases.item(i);
            String className = testcase.getAttribute("classname");
            String name = testcase.getAttribute("name");
            testNames.add(className + "#" + name);

            if (hasChildElement(testcase, "failure")) {
                failures++;
            } else if (hasChildElement(testcase, "error")) {
                errors++;
            } else if (hasChildElement(testcase, "skipped")) {
                skipped++;
            }

            String testKey = getTestKeyProperty(testcase);
            if (testKey != null) {
                annotated++;
                testKeys.add(testKey);
            }
        }

        int passed = total - failures - errors - skipped;
        return new ReportSummary(total, passed, failures, errors, skipped, annotated, testKeys, testNames);
    }

    public static MergeAnalysis analyzeMerge(List<File> reportFiles) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();

        int totalTestcases = 0;
        Map<String, Integer> testOccurrences = new LinkedHashMap<>();
        List<FileAnalysis> fileAnalyses = new ArrayList<>();

        for (File reportFile : reportFiles) {
            Document doc = builder.parse(reportFile);
            doc.getDocumentElement().normalize();

            NodeList testcases = doc.getElementsByTagName("testcase");
            int fileTestCount = testcases.getLength();
            totalTestcases += fileTestCount;

            int annotatedCount = 0;
            List<String> fileTestKeys = new ArrayList<>();

            for (int i = 0; i < testcases.getLength(); i++) {
                Element testcase = (Element) testcases.item(i);
                String className = testcase.getAttribute("classname");
                String name = testcase.getAttribute("name");
                String key = className + "#" + name;
                testOccurrences.merge(key, 1, Integer::sum);

                String testKey = getTestKeyProperty(testcase);
                if (testKey != null) {
                    annotatedCount++;
                    fileTestKeys.add(testKey);
                }
            }

            fileAnalyses.add(new FileAnalysis(
                    reportFile.getName(), fileTestCount, annotatedCount, fileTestKeys));
        }

        int uniqueTests = testOccurrences.size();
        Set<String> duplicateNames = new LinkedHashSet<>();
        int duplicateCount = 0;
        for (Map.Entry<String, Integer> entry : testOccurrences.entrySet()) {
            if (entry.getValue() > 1) {
                duplicateCount++;
                duplicateNames.add(entry.getKey());
            }
        }

        return new MergeAnalysis(reportFiles.size(), totalTestcases, uniqueTests,
                duplicateCount, duplicateNames, fileAnalyses);
    }

    private static boolean hasChildElement(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                Element child = (Element) children.item(i);
                if (tagName.equals(child.getTagName())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String getTestKeyProperty(Element testcase) {
        NodeList children = testcase.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                Element child = (Element) children.item(i);
                if ("properties".equals(child.getTagName())) {
                    NodeList props = child.getElementsByTagName("property");
                    for (int j = 0; j < props.getLength(); j++) {
                        Element prop = (Element) props.item(j);
                        if ("test_key".equals(prop.getAttribute("name"))) {
                            return prop.getAttribute("value");
                        }
                    }
                }
            }
        }
        return null;
    }
}
