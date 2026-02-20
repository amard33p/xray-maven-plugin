package app.getxray.xray;

import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.util.*;

public class JUnitReportMerger {

    /**
     * Merge multiple JUnit XML reports into a single report.
     * Files should be ordered earliest-first; for duplicate testcases,
     * the last occurrence wins.
     *
     * @param junitReports list of JUnit XML files, ordered by timestamp (earliest first)
     * @param outputFile   the merged output file
     * @return the merged output file
     * @throws Exception if parsing or writing fails
     */
    public static File merge(List<File> junitReports, File outputFile) throws Exception {
        if (junitReports == null || junitReports.isEmpty()) {
            throw new IllegalArgumentException("junitReports list cannot be null or empty");
        }

        if (junitReports.size() == 1) {
            return junitReports.get(0);
        }

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();

        Map<String, Element> testCaseMap = new LinkedHashMap<>();
        Element mergedTestsuite = null;
        Document mergedDoc = null;

        for (File reportFile : junitReports) {
            Document doc = builder.parse(reportFile);
            doc.getDocumentElement().normalize();

            NodeList testsuites = doc.getElementsByTagName("testsuite");
            if (testsuites.getLength() == 0) {
                continue;
            }

            Element testsuite = (Element) testsuites.item(0);

            if (mergedDoc == null) {
                mergedDoc = builder.newDocument();
                mergedTestsuite = (Element) mergedDoc.importNode(testsuite, false);
                mergedDoc.appendChild(mergedTestsuite);
                
                NodeList properties = testsuite.getElementsByTagName("properties");
                if (properties.getLength() > 0) {
                    Node propertiesNode = mergedDoc.importNode(properties.item(0), true);
                    mergedTestsuite.appendChild(propertiesNode);
                }
            }

            NodeList testcases = testsuite.getElementsByTagName("testcase");
            for (int i = 0; i < testcases.getLength(); i++) {
                Element testcase = (Element) testcases.item(i);
                String className = testcase.getAttribute("classname");
                String name = testcase.getAttribute("name");
                String key = className + "#" + name;

                Element importedTestcase = (Element) mergedDoc.importNode(testcase, true);
                testCaseMap.put(key, importedTestcase);
            }
        }

        if (mergedDoc == null || mergedTestsuite == null) {
            throw new IllegalStateException("No valid testsuite elements found in any report");
        }

        for (Element testcase : testCaseMap.values()) {
            mergedTestsuite.appendChild(testcase);
        }

        updateTestsuiteCounts(mergedTestsuite);

        TransformerFactory transformerFactory = TransformerFactory.newInstance();
        Transformer transformer = transformerFactory.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        
        DOMSource source = new DOMSource(mergedDoc);
        StreamResult result = new StreamResult(outputFile);
        transformer.transform(source, result);

        return outputFile;
    }

    private static void updateTestsuiteCounts(Element testsuite) {
        NodeList testcases = testsuite.getElementsByTagName("testcase");
        int total = testcases.getLength();
        int failures = 0;
        int errors = 0;
        int skipped = 0;

        for (int i = 0; i < testcases.getLength(); i++) {
            Element testcase = (Element) testcases.item(i);
            
            NodeList failureNodes = testcase.getElementsByTagName("failure");
            if (failureNodes.getLength() > 0) {
                failures++;
                continue;
            }
            
            NodeList errorNodes = testcase.getElementsByTagName("error");
            if (errorNodes.getLength() > 0) {
                errors++;
                continue;
            }
            
            NodeList skippedNodes = testcase.getElementsByTagName("skipped");
            if (skippedNodes.getLength() > 0) {
                skipped++;
            }
        }

        testsuite.setAttribute("tests", String.valueOf(total));
        testsuite.setAttribute("failures", String.valueOf(failures));
        testsuite.setAttribute("errors", String.valueOf(errors));
        testsuite.setAttribute("skipped", String.valueOf(skipped));
    }
}
