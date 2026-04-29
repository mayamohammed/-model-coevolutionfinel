package com.coevolution.migrator;

import com.coevolution.migrator.XmiConformanceValidator.ValidationReport;
import com.coevolution.migrator.XmiConformanceValidator.XmiValidationResult;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class XmiReportExporter {

    private final String reportsDirPath;

    public XmiReportExporter(String reportsDirPath) {
        this.reportsDirPath = reportsDirPath;
        new File(reportsDirPath).mkdirs();
    }

    // ─── Export JSON ────────────────────────────────────────────────────────
    public String exportJson(XmiMigrationResult migration,
                             ValidationReport validation) throws Exception {

        String timestamp = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));

        File outFile = new File(reportsDirPath, "xmi-report-" + timestamp + ".json");

        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append("  \"timestamp\": \"").append(timestamp).append("\",\n");

        // Section migration
        sb.append("  \"migration\": {\n");
        sb.append("    \"total\": ").append(migration.total).append(",\n");
        sb.append("    \"success\": ").append(migration.success).append(",\n");
        sb.append("    \"failed\": ").append(migration.failed).append(",\n");
        sb.append("    \"avg_duration_ms\": ").append(migration.avgDurationMs).append(",\n");
        sb.append("    \"output_dir\": \"")
          .append(migration.outputDir.replace("\\", "/")).append("\"\n");
        sb.append("  },\n");

        // Section validation
        sb.append("  \"validation\": {\n");
        sb.append("    \"total\": ").append(validation.total).append(",\n");
        sb.append("    \"valid\": ").append(validation.valid).append(",\n");
        sb.append("    \"invalid\": ").append(validation.invalid).append(",\n");

        double rate = validation.total > 0
            ? (validation.valid * 100.0 / validation.total) : 0.0;
        sb.append(String.format("    \"validity_rate_pct\": %.1f,\n", rate));

        // Détail des fichiers invalides seulement
        sb.append("    \"invalid_files\": [\n");
        boolean first = true;
        for (XmiValidationResult r : validation.results) {
            if (r.valid) continue;
            if (!first) sb.append(",\n");
            first = false;
            sb.append("      {\n");
            sb.append("        \"file\": \"").append(r.fileName).append("\",\n");
            sb.append("        \"errors\": [");
            sb.append(toJsonArray(r.errors));
            sb.append("],\n");
            sb.append("        \"warnings\": [");
            sb.append(toJsonArray(r.warnings));
            sb.append("]\n");
            sb.append("      }");
        }
        sb.append("\n    ]\n");
        sb.append("  }\n");
        sb.append("}\n");

        Files.writeString(outFile.toPath(), sb.toString(), StandardCharsets.UTF_8);
        System.out.println("✅ Rapport JSON exporté : " + outFile.getAbsolutePath());
        return outFile.getAbsolutePath();
    }

    // ─── Export CSV ─────────────────────────────────────────────────────────
    public String exportCsv(XmiMigrationResult migration,
                            ValidationReport validation) throws Exception {

        String timestamp = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));

        File outFile = new File(reportsDirPath, "xmi-report-" + timestamp + ".csv");

        StringBuilder sb = new StringBuilder();
        sb.append("fichier,migre,valide,erreurs,warnings\n");

        for (XmiValidationResult r : validation.results) {
            sb.append(r.fileName).append(",");
            sb.append("true,");  // si dans validation → migré avec succès
            sb.append(r.valid).append(",");
            sb.append(r.errors.size()).append(",");
            sb.append(r.warnings.size()).append("\n");
        }

        // Ligne récap
        sb.append("\nTOTAL,")
          .append(migration.total).append(",")
          .append(validation.valid).append(",")
          .append(validation.invalid).append(",0\n");

        Files.writeString(outFile.toPath(), sb.toString(), StandardCharsets.UTF_8);
        System.out.println("✅ Rapport CSV exporté  : " + outFile.getAbsolutePath());
        return outFile.getAbsolutePath();
    }

    // ─── Helper ─────────────────────────────────────────────────────────────
    private String toJsonArray(java.util.List<String> items) {
        if (items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append("\"").append(items.get(i).replace("\"", "'")).append("\"");
        }
        return sb.toString();
    }
}