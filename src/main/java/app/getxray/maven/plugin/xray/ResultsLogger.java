package app.getxray.maven.plugin.xray;

import app.getxray.xray.JUnitReportAnalyzer;
import app.getxray.xray.JUnitReportMerger;
import org.apache.maven.plugin.logging.Log;

import java.io.File;
import java.util.List;

public class ResultsLogger {

    private final Log log;

    public ResultsLogger(Log log) {
        this.log = log;
    }

    public void logDryRunStart() {
        log.info("============================================================");
        log.info("DRY RUN - No results will be uploaded to Xray");
        log.info("============================================================");
        log.info("");
    }

    public void logConfiguration(String reportFormat, String reportFile, Boolean mergeReports,
                                  Boolean cloud, String projectKey, String testPlanKey, String testExecKey) {
        log.info("Configuration:");
        log.info("  reportFormat:  " + reportFormat);
        log.info("  reportFile:    " + reportFile);
        log.info("  mergeReports:  " + mergeReports);
        log.info("  cloud:         " + cloud);
        if (projectKey != null) log.info("  projectKey:    " + projectKey);
        if (testPlanKey != null) log.info("  testPlanKey:   " + testPlanKey);
        if (testExecKey != null) log.info("  testExecKey:   " + testExecKey);
        log.info("");
    }

    public void logDiscoveredFiles(String[] reportFiles) {
        log.info("Found " + reportFiles.length + " report file(s):");
        for (String rf : reportFiles) {
            log.info("  - " + rf);
        }
        log.info("");
    }

    public void logPerFileAnalysis(List<File> fileList) {
        for (File f : fileList) {
            try {
                JUnitReportAnalyzer.ReportSummary summary = JUnitReportAnalyzer.analyzeReport(f);
                log.info("--- " + f.getName() + " ---");
                log.info("  Total testcases:    " + summary.totalTestcases);
                log.info("  Passed:             " + summary.passed);
                log.info("  Failures:           " + summary.failures);
                log.info("  Errors:             " + summary.errors);
                log.info("  Skipped:            " + summary.skipped);
                log.info("  @XrayTest annotated: " + summary.annotatedTests);
                if (!summary.testKeys.isEmpty()) {
                    log.info("  Test keys:          " + String.join(", ", summary.testKeys));
                }
                log.info("");
            } catch (Exception ex) {
                log.debug("Could not analyze report " + f.getName() + ": " + ex.getMessage());
            }
        }
    }

    public void logFinalResultSingleFile(File file) {
        try {
            JUnitReportAnalyzer.ReportSummary summary = JUnitReportAnalyzer.analyzeReport(file);
            logFinalResult(summary);
        } catch (Exception ex) {
            log.debug("Could not analyze report " + file.getName() + ": " + ex.getMessage());
        }
    }

    public void logMultipleFilesWithoutMerge() {
        log.warn("Multiple report files found but mergeReports=false.");
        log.warn("Each file will be uploaded separately. Set mergeReports=true to merge them.");
        log.info("");
        log.info("============================================================");
        log.info("FINAL RESULT (what would be uploaded to Xray)");
        log.info("============================================================");
        log.warn("Each file will be uploaded as a separate result.");
    }

    public void logPreMergeAnalysis(List<File> reportFiles) {
        try {
            for (File f : reportFiles) {
                JUnitReportAnalyzer.ReportSummary summary = JUnitReportAnalyzer.analyzeReport(f);
                log.debug("--- " + f.getName() + " ---");
                log.debug("  Total testcases: " + summary.totalTestcases +
                        " (" + summary.passed + " passed, " + summary.failures + " failed, " +
                        summary.errors + " errors, " + summary.skipped + " skipped)");
                if (summary.annotatedTests > 0) {
                    log.debug("  @XrayTest annotated: " + summary.annotatedTests);
                }
            }
        } catch (Exception ex) {
            log.debug("Could not analyze reports: " + ex.getMessage());
        }
    }

    public void logMergeAnalysis(List<File> fileList) {
        logMergeAnalysisInternal(fileList, true);
    }

    public void logMergeAnalysis(List<File> reportFiles, File mergedFile) {
        logMergeAnalysisInternal(reportFiles, false, mergedFile);
    }

    private void logMergeAnalysisInternal(List<File> fileList, boolean isDryRun) {
        logMergeAnalysisInternal(fileList, isDryRun, null);
    }

    private void logMergeAnalysisInternal(List<File> fileList, boolean isDryRun, File mergedFile) {
        try {
            JUnitReportAnalyzer.MergeAnalysis mergeAnalysis = JUnitReportAnalyzer.analyzeMerge(fileList);

            if (isDryRun) {
                log.info("============================================================");
                log.info("MERGE ANALYSIS (mergeReports=true)");
                log.info("============================================================");
                log.info("  Total testcases across all files: " + mergeAnalysis.totalTestcasesAcrossFiles);
                log.info("  Unique testcases after merge:     " + mergeAnalysis.uniqueTestcases);
                log.info("  Duplicate testcases (rerun):      " + mergeAnalysis.duplicateTestcases);
                if (!mergeAnalysis.duplicateTestNames.isEmpty()) {
                    log.info("");
                    log.info("  Rerun tests (latest result wins):");
                    for (String dup : mergeAnalysis.duplicateTestNames) {
                        log.info("    - " + dup);
                    }
                }

                log.info("");
                File tempMergedFile = File.createTempFile("xray-dryrun-merged-", ".xml");
                tempMergedFile.deleteOnExit();
                JUnitReportMerger.merge(fileList, tempMergedFile);

                JUnitReportAnalyzer.ReportSummary mergedSummary = JUnitReportAnalyzer.analyzeReport(tempMergedFile);
                log.info("Merged report written to: " + tempMergedFile.getAbsolutePath());
                log.info("");
                logFinalResult(mergedSummary);
            } else {
                // Actual import mode: compact format
                log.info("Merge summary: " + mergeAnalysis.totalTestcasesAcrossFiles +
                        " testcases across files → " + mergeAnalysis.uniqueTestcases + " unique after merge");
                if (mergeAnalysis.duplicateTestcases > 0) {
                    log.info("  Rerun tests detected: " + mergeAnalysis.duplicateTestcases +
                            " (latest result wins)");
                    for (String dup : mergeAnalysis.duplicateTestNames) {
                        log.debug("    - " + dup);
                    }
                }

                JUnitReportAnalyzer.ReportSummary mergedSummary = JUnitReportAnalyzer.analyzeReport(mergedFile);
                log.info("Final result: " + mergedSummary.totalTestcases + " tests (" +
                        mergedSummary.passed + " passed, " + mergedSummary.failures + " failed, " +
                        mergedSummary.errors + " errors, " + mergedSummary.skipped + " skipped)");
                if (mergedSummary.annotatedTests > 0) {
                    log.info("  @XrayTest annotated: " + mergedSummary.annotatedTests);
                }
            }
        } catch (Exception ex) {
            log.debug("Could not analyze merged report: " + ex.getMessage());
        }
    }

    public void logDryRun(String[] reportFiles, String reportFormat, String reportFile, Boolean mergeReports,
                          Boolean cloud, String projectKey, String testPlanKey, String testExecKey) {
        logDryRunStart();
        logConfiguration(reportFormat, reportFile, mergeReports, cloud, projectKey, testPlanKey, testExecKey);
        logDiscoveredFiles(reportFiles);

        try {
            java.util.List<File> fileList = new java.util.ArrayList<>();
            for (String rf : reportFiles) {
                fileList.add(new File(rf));
            }

            logPerFileAnalysis(fileList);

            if (Boolean.TRUE.equals(mergeReports) && fileList.size() > 1) {
                logMergeAnalysis(fileList);
            } else if (fileList.size() == 1) {
                logFinalResultSingleFile(fileList.get(0));
            } else if (fileList.size() > 1) {
                logMultipleFilesWithoutMerge();
            }
        } catch (Exception ex) {
            log.error("Dry run analysis failed: " + ex.getMessage());
        }

        log.info("");
        log.info("DRY RUN COMPLETE - No data was sent to Xray.");
    }

    private void logFinalResult(JUnitReportAnalyzer.ReportSummary summary) {
        log.info("============================================================");
        log.info("FINAL RESULT (what would be uploaded to Xray)");
        log.info("============================================================");
        log.info("  Total tests:         " + summary.totalTestcases);
        log.info("  Passed:              " + summary.passed);
        log.info("  Failures:            " + summary.failures);
        log.info("  Errors:              " + summary.errors);
        log.info("  Skipped:             " + summary.skipped);
        log.info("  @XrayTest annotated: " + summary.annotatedTests);
        if (!summary.testKeys.isEmpty()) {
            log.info("  Test keys:           " + String.join(", ", summary.testKeys));
        }
    }
}
