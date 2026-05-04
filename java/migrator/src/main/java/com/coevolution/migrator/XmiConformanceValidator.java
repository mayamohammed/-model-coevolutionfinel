package com.coevolution.migrator;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XmiConformanceValidator {

    public ValidationReport validateAll(File xmiOutputDir, File v2EcoreFile) {
        ValidationReport report = new ValidationReport();
        String expectedNsUri = extractNsUri(v2EcoreFile);
        System.out.println("[VAL] expectedNsUri = " + expectedNsUri);
        if (!xmiOutputDir.exists() || !xmiOutputDir.isDirectory()) return report;
        File[] files = xmiOutputDir.listFiles(
                f -> f.isFile() && f.getName().toLowerCase().endsWith(".xmi"));
        if (files == null || files.length == 0) return report;
        for (File f : files) {
            report.total++;
            try {
                String xml = Files.readString(f.toPath(), StandardCharsets.UTF_8);
                List<String> errors = new ArrayList<>();
                if (!expectedNsUri.isBlank() && !xml.contains(expectedNsUri))
                    errors.add("nsURI mismatch: expected " + expectedNsUri);
                if (!xml.contains("<") || xml.isBlank())
                    errors.add("File appears empty or malformed");
                boolean ok = errors.isEmpty();
                if (ok) report.valid++; else report.invalid++;
                report.fileReports.add(new FileValidation(f.getName(), ok, errors));
                System.out.println("[VAL] " + (ok ? "VALID  " : "INVALID") + ": " + f.getName());
            } catch (Exception ex) {
                report.invalid++;
                report.fileReports.add(new FileValidation(
                        f.getName(), false, List.of("Read error: " + ex.getMessage())));
            }
        }
        System.out.printf("[VAL] Done: %d/%d valid%n", report.valid, report.total);
        return report;
    }

    private String extractNsUri(File ecoreFile) {
        if (ecoreFile == null || !ecoreFile.exists()) return "";
        try {
            String content = Files.readString(ecoreFile.toPath(), StandardCharsets.UTF_8);
            Matcher m = Pattern.compile("nsURI\\s*=\\s*\"([^\"]+)\"").matcher(content);
            if (m.find()) return m.group(1);
        } catch (Exception ignored) {}
        return "";
    }

    public static class ValidationReport {
        public int total = 0, valid = 0, invalid = 0;
        public final List<FileValidation> fileReports = new ArrayList<>();
    }

    public static class FileValidation {
        public final String fileName;
        public final boolean valid;
        public final List<String> errors;
        public FileValidation(String f, boolean v, List<String> e) {
            fileName=f; valid=v; errors=e;
        }
    }
}

