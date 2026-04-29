package com.coevolution.migrator;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XmiConformanceValidator {

    public static class XmiValidationResult {
        public String       fileName;
        public boolean      valid;
        public List<String> errors   = new ArrayList<>();
        public List<String> warnings = new ArrayList<>();
    }

    public static class ValidationReport {
        public int                       total;
        public int                       valid;
        public int                       invalid;
        public List<XmiValidationResult> results = new ArrayList<>();
    }

    public ValidationReport validateAll(File migratedDir, File m2EcoreFile) throws Exception {
        List<String> expectedAttrs    = extractExpectedAttributes(m2EcoreFile);
        List<String> forbiddenClasses = new ArrayList<>();

        ValidationReport report = new ValidationReport();

        File[] xmiFiles = migratedDir.listFiles(f -> f.getName().endsWith(".xmi"));
        if (xmiFiles == null || xmiFiles.length == 0) {
            System.err.println("[VAL] Aucun XMI dans : " + migratedDir.getAbsolutePath());
            return report;
        }

        for (File xmiFile : xmiFiles) {
            XmiValidationResult r = validateOne(xmiFile, expectedAttrs, forbiddenClasses);
            report.results.add(r);
            report.total++;
            if (r.valid) report.valid++;
            else         report.invalid++;
            System.out.println("[VAL] " + (r.valid ? "✅" : "❌") + " " + r.fileName);
        }

        return report;
    }

    private XmiValidationResult validateOne(File xmiFile,
                                            List<String> expectedAttrs,
                                            List<String> forbiddenClasses) throws Exception {
        XmiValidationResult result = new XmiValidationResult();
        result.fileName = xmiFile.getName();

        String xml = Files.readString(xmiFile.toPath(), StandardCharsets.UTF_8);

        if (!xml.contains("<")) {
            result.errors.add("Fichier XML mal formé");
            result.valid = false;
            return result;
        }

        for (String forbidden : forbiddenClasses) {
            if (xml.contains("<" + forbidden))
                result.errors.add("Classe supprimée encore présente : " + forbidden);
        }

        for (String attr : expectedAttrs) {
            if (!xml.contains(attr + "=") && !xml.contains(attr + " "))
                result.warnings.add("Attribut attendu non trouvé : " + attr);
        }

        result.valid = result.errors.isEmpty();
        return result;
    }

    private List<String> extractExpectedAttributes(File ecoreFile) throws Exception {
        List<String> attrs = new ArrayList<>();
        String xml = Files.readString(ecoreFile.toPath(), StandardCharsets.UTF_8);
        Pattern p = Pattern.compile("eStructuralFeatures[^>]*name=\"([^\"]+)\"");
        Matcher m = p.matcher(xml);
        while (m.find()) attrs.add(m.group(1));
        return attrs;
    }
}