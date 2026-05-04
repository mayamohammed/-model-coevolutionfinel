# Crée les 4 fichiers Java XMI sans BOM (UTF-8 pure)
# Usage: .\create_xmi_nobom.ps1
# Exécuter depuis: C:\...\java\migrator

$TARGET  = "src\main\java\com\coevolution\migrator"
$UTF8NoBOM = New-Object System.Text.UTF8Encoding $false
New-Item -ItemType Directory -Force -Path $TARGET | Out-Null
Write-Host "📁 $TARGET" -ForegroundColor Cyan

function Write-Java($path, $code) {
    [System.IO.File]::WriteAllText($path, $code, (New-Object System.Text.UTF8Encoding $false))
    Write-Host "✅ $(Split-Path $path -Leaf)" -ForegroundColor Green
}

# ── 1. XmiMigrationResult.java ───────────────────────────────────────────────
Write-Java "$TARGET\XmiMigrationResult.java" @'
package com.coevolution.migrator;

import java.util.ArrayList;
import java.util.List;

public class XmiMigrationResult {

    public int    total         = 0;
    public int    success       = 0;
    public int    failed        = 0;
    public long   avgDurationMs = 0;
    public String outputDir     = "";

    public final List<FileResult> fileResults = new ArrayList<>();

    public static class FileResult {
        public final String  inputFile;
        public final String  outputFile;
        public final boolean success;
        public final String  errorMessage;
        public final long    durationMs;

        public FileResult(String inputFile, String outputFile,
                          boolean success, String errorMessage, long durationMs) {
            this.inputFile    = inputFile;
            this.outputFile   = outputFile;
            this.success      = success;
            this.errorMessage = errorMessage;
            this.durationMs   = durationMs;
        }
    }

    @Override
    public String toString() {
        return String.format(
            "XmiMigrationResult{total=%d, success=%d, failed=%d, avgMs=%d}",
            total, success, failed, avgDurationMs);
    }
}
'@

# ── 2. XmiConformanceValidator.java ─────────────────────────────────────────
Write-Java "$TARGET\XmiConformanceValidator.java" @'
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
        ValidationReport report        = new ValidationReport();
        String           expectedNsUri = extractNsUri(v2EcoreFile);

        System.out.println("[VAL] expectedNsUri = " + expectedNsUri);

        if (!xmiOutputDir.exists() || !xmiOutputDir.isDirectory()) {
            System.err.println("[VAL] Output dir not found: " + xmiOutputDir.getAbsolutePath());
            return report;
        }

        File[] files = xmiOutputDir.listFiles(
                f -> f.isFile() && f.getName().toLowerCase().endsWith(".xmi"));

        if (files == null || files.length == 0) {
            System.out.println("[VAL] No XMI files to validate.");
            return report;
        }

        for (File f : files) {
            report.total++;
            try {
                String       xml    = Files.readString(f.toPath(), StandardCharsets.UTF_8);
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
                System.err.println("[VAL] ERROR: " + f.getName() + " - " + ex.getMessage());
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
        public int total   = 0;
        public int valid   = 0;
        public int invalid = 0;
        public final List<FileValidation> fileReports = new ArrayList<>();
    }

    public static class FileValidation {
        public final String       fileName;
        public final boolean      valid;
        public final List<String> errors;

        public FileValidation(String fileName, boolean valid, List<String> errors) {
            this.fileName = fileName;
            this.valid    = valid;
            this.errors   = errors;
        }
    }
}
'@

# ── 3. XmiReportExporter.java ────────────────────────────────────────────────
Write-Java "$TARGET\XmiReportExporter.java" @'
package com.coevolution.migrator;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;

public class XmiReportExporter {

    private final String reportsDir;

    public XmiReportExporter(String reportsDir) {
        this.reportsDir = reportsDir;
        new File(reportsDir).mkdirs();
    }

    public String exportJson(XmiMigrationResult mig,
                             XmiConformanceValidator.ValidationReport val) {
        String ts  = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        File   out = new File(reportsDir, "xmi_report_" + ts + ".json");

        StringBuilder sb = new StringBuilder();
        sb.append("{\n  \"migration\": {\n");
        sb.append("    \"total\":         ").append(mig.total).append(",\n");
        sb.append("    \"success\":       ").append(mig.success).append(",\n");
        sb.append("    \"failed\":        ").append(mig.failed).append(",\n");
        sb.append("    \"avgDurationMs\": ").append(mig.avgDurationMs).append(",\n");
        sb.append("    \"outputDir\":     \"").append(esc(mig.outputDir)).append("\",\n");
        sb.append("    \"files\": [\n");
        for (int i = 0; i < mig.fileResults.size(); i++) {
            XmiMigrationResult.FileResult fr = mig.fileResults.get(i);
            sb.append("      { \"input\": \"").append(esc(new File(fr.inputFile).getName()))
              .append("\", \"output\": \"")
              .append(fr.outputFile != null ? esc(new File(fr.outputFile).getName()) : "")
              .append("\", \"success\": ").append(fr.success)
              .append(", \"durationMs\": ").append(fr.durationMs);
            if (fr.errorMessage != null && !fr.errorMessage.isBlank())
                sb.append(", \"error\": \"").append(esc(fr.errorMessage)).append("\"");
            sb.append(" }");
            if (i < mig.fileResults.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("    ]\n  },\n");
        sb.append("  \"validation\": {\n");
        sb.append("    \"total\":   ").append(val.total).append(",\n");
        sb.append("    \"valid\":   ").append(val.valid).append(",\n");
        sb.append("    \"invalid\": ").append(val.invalid).append(",\n");
        sb.append("    \"files\": [\n");
        for (int i = 0; i < val.fileReports.size(); i++) {
            XmiConformanceValidator.FileValidation fv = val.fileReports.get(i);
            sb.append("      { \"file\": \"").append(esc(fv.fileName))
              .append("\", \"valid\": ").append(fv.valid);
            if (!fv.errors.isEmpty()) {
                sb.append(", \"errors\": [");
                for (int j = 0; j < fv.errors.size(); j++) {
                    sb.append("\"").append(esc(fv.errors.get(j))).append("\"");
                    if (j < fv.errors.size() - 1) sb.append(", ");
                }
                sb.append("]");
            }
            sb.append(" }");
            if (i < val.fileReports.size() - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("    ]\n  }\n}\n");

        write(out, sb.toString());
        System.out.println("[XMI-EXPORT] JSON: " + out.getAbsolutePath());
        return out.getAbsolutePath();
    }

    public String exportCsv(XmiMigrationResult mig,
                            XmiConformanceValidator.ValidationReport val) {
        String ts  = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date());
        File   out = new File(reportsDir, "xmi_report_" + ts + ".csv");

        StringBuilder sb = new StringBuilder();
        sb.append("file,migrationSuccess,durationMs,valid,errors\n");

        for (XmiMigrationResult.FileResult fr : mig.fileResults) {
            String inName  = new File(fr.inputFile).getName();
            String outName = fr.outputFile != null ? new File(fr.outputFile).getName() : "";
            String valid   = "?";
            String errors  = "";
            for (XmiConformanceValidator.FileValidation fv : val.fileReports) {
                if (fv.fileName.equals(outName) || fv.fileName.equals(inName)) {
                    valid  = String.valueOf(fv.valid);
                    errors = String.join("; ", fv.errors);
                    break;
                }
            }
            sb.append(csv(inName)).append(",")
              .append(fr.success).append(",")
              .append(fr.durationMs).append(",")
              .append(valid).append(",")
              .append(csv(errors)).append("\n");
        }

        write(out, sb.toString());
        System.out.println("[XMI-EXPORT] CSV: " + out.getAbsolutePath());
        return out.getAbsolutePath();
    }

    private void write(File f, String content) {
        try {
            Files.writeString(f.toPath(), content, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ex) {
            System.err.println("[XMI-EXPORT] Error writing " + f.getName()
                    + ": " + ex.getMessage());
        }
    }

    private String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", " ").replace("\r", "");
    }

    private String csv(String s) {
        if (s == null || s.isBlank()) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n"))
            return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }
}
'@

# ── 4. XmiTransformationRunner.java ─────────────────────────────────────────
Write-Java "$TARGET\XmiTransformationRunner.java" @'
package com.coevolution.migrator;

import com.coevolution.migrator.TransformationGenerator.MigrationPlan;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XmiTransformationRunner {

    private final String outputDirPath;
    private String dataDir = null;

    public XmiTransformationRunner(String outputDirPath) {
        this.outputDirPath = outputDirPath;
        new File(outputDirPath).mkdirs();
    }

    public void setDataDir(String dataDir) {
        this.dataDir = dataDir;
    }

    public XmiMigrationResult run(MigrationPlan plan, List<File> xmiFiles) throws Exception {
        XmiMigrationResult result = new XmiMigrationResult();
        result.outputDir = outputDirPath;
        result.total     = xmiFiles.size();
        long totalMs     = 0;

        System.out.println("[XMI] Starting migration — " + xmiFiles.size() + " file(s)");
        for (String a : plan.getActions())
            System.out.println("[XMI]   ACTION = " + a);

        for (File xmiFile : xmiFiles) {
            long start        = System.currentTimeMillis();
            File resolvedFile = null;
            File outFile      = null;
            try {
                resolvedFile = resolveXmiFile(xmiFile);

                if (!resolvedFile.exists()) {
                    long dur = System.currentTimeMillis() - start;
                    result.failed++;
                    result.fileResults.add(new XmiMigrationResult.FileResult(
                            xmiFile.getAbsolutePath(), null, false, "File not found", dur));
                    System.err.println("[XMI] NOT FOUND: " + xmiFile.getName());
                    totalMs += dur;
                    continue;
                }

                String xml = Files.readString(resolvedFile.toPath(), StandardCharsets.UTF_8);

                if (plan.getV2NsUri() != null && !plan.getV2NsUri().isBlank())
                    xml = updateNsUri(xml, plan.getV2NsUri());

                for (String action : plan.getActions())
                    xml = applyAction(xml, action);

                String outName = buildOutputName(resolvedFile.getName());
                outFile = new File(outputDirPath, outName);
                Files.writeString(outFile.toPath(), xml, StandardCharsets.UTF_8);

                long dur = System.currentTimeMillis() - start;
                result.success++;
                result.fileResults.add(new XmiMigrationResult.FileResult(
                        resolvedFile.getAbsolutePath(), outFile.getAbsolutePath(),
                        true, null, dur));
                System.out.println("[XMI] OK: " + resolvedFile.getName()
                        + " -> " + outFile.getName() + " (" + dur + " ms)");

            } catch (Exception e) {
                long dur = System.currentTimeMillis() - start;
                result.failed++;
                result.fileResults.add(new XmiMigrationResult.FileResult(
                        xmiFile.getAbsolutePath(),
                        outFile != null ? outFile.getAbsolutePath() : null,
                        false, e.getMessage(), dur));
                System.err.println("[XMI] FAILED: " + xmiFile.getName() + " - " + e.getMessage());
                e.printStackTrace();
            }
            totalMs += System.currentTimeMillis() - start;
        }

        result.avgDurationMs = result.total > 0 ? totalMs / result.total : 0;
        System.out.println("[XMI] Done: " + result.success + "/" + result.total
                + " succeeded, " + result.failed + " failed.");
        return result;
    }

    private String buildOutputName(String inputName) {
        String name = inputName.replaceAll("_v1([-.])", "_v2$1");
        if (name.equals(inputName)) {
            int dot = inputName.lastIndexOf(".");
            name = dot >= 0
                    ? inputName.substring(0, dot) + "_v2" + inputName.substring(dot)
                    : inputName + "_v2";
        }
        return name;
    }

    private File resolveXmiFile(File xmiFile) {
        if (xmiFile.exists()) return xmiFile;
        if (dataDir != null) {
            File c = new File(dataDir, xmiFile.getName());
            if (c.exists()) return c;
        }
        File c2 = new File(System.getProperty("user.dir"), xmiFile.getName());
        if (c2.exists()) return c2;
        File c3 = new File(System.getProperty("user.dir")
                + File.separator + "data", xmiFile.getName());
        if (c3.exists()) return c3;
        return xmiFile;
    }

    private String updateNsUri(String xml, String newNsUri) {
        Pattern      p  = Pattern.compile(
                "(xmlns:)([a-zA-Z0-9_]+)(\\s*=\\s*\")([^\"]+)(\")",
                Pattern.MULTILINE);
        Matcher      m  = p.matcher(xml);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String prefix = m.group(2);
            if (!prefix.equals("xmi") && !prefix.equals("xsi") && !prefix.equals("ecore")) {
                m.appendReplacement(sb, Matcher.quoteReplacement(
                        m.group(1) + prefix + m.group(3) + newNsUri + m.group(5)));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String applyAction(String xml, String action) {
        if (action == null || action.isBlank()) return xml;

        if (action.startsWith("RENAME ATTRIBUTE")) {
            Pattern p = Pattern.compile(
                    "RENAME ATTRIBUTE\\s+([\\w:]+)\\s*->\\s*([\\w:]+)",
                    Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String oldAttr = lastName(m.group(1));
                String newAttr = lastName(m.group(2));
                if (!oldAttr.equals(newAttr)) {
                    xml = xml.replaceAll(
                            "(?<![\\w-])" + Pattern.quote(oldAttr) + "\\s*=\\s*\"",
                            newAttr + "=\"");
                    System.out.println("[XMI] RENAME attr: " + oldAttr + " -> " + newAttr);
                }
            }
        } else if (action.startsWith("RENAME CLASS")) {
            Pattern p = Pattern.compile(
                    "RENAME CLASS\\s+(\\w+)\\s*->\\s*(\\w+)", Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String oldCls = m.group(1);
                String newCls = m.group(2);
                xml = xml.replaceAll("<"  + Pattern.quote(oldCls) + "(?=\\s|>|/>)", "<"  + newCls);
                xml = xml.replaceAll("</" + Pattern.quote(oldCls) + ">",             "</" + newCls + ">");
                xml = xml.replaceAll(
                        "(xsi:type\\s*=\\s*\"[^\":]*:)" + Pattern.quote(oldCls) + "\"",
                        "$1" + newCls + "\"");
                System.out.println("[XMI] RENAME class: " + oldCls + " -> " + newCls);
            }
        } else if (action.startsWith("DELETE CLASS") || action.startsWith("REMOVE CLASS")) {
            String cls = extractFirstToken(action, 2);
            if (!cls.isBlank()) {
                xml = xml.replaceAll(
                        "(?s)<" + Pattern.quote(cls) + "(\\s[^>]*)?>.*?</" + Pattern.quote(cls) + ">", "");
                xml = xml.replaceAll("<" + Pattern.quote(cls) + "(\\s[^>]*)?/>", "");
                xml = xml.replaceAll(
                        "(?s)<[a-zA-Z0-9_]+:" + Pattern.quote(cls)
                        + "(\\s[^>]*)?>.*?</[a-zA-Z0-9_]+:" + Pattern.quote(cls) + ">", "");
                xml = xml.replaceAll("<[a-zA-Z0-9_]+:" + Pattern.quote(cls) + "(\\s[^>]*)?/>", "");
                System.out.println("[XMI] DELETE class: " + cls);
            }
        } else if (action.startsWith("DELETE ATTRIBUTE") || action.startsWith("REMOVE ATTRIBUTE")) {
            Pattern p = Pattern.compile(
                    "(?:DELETE|REMOVE)\\s+ATTRIBUTE\\s+([\\w:]+)", Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String attrName = lastName(m.group(1));
                xml = xml.replaceAll(
                        "\\s+" + Pattern.quote(attrName) + "\\s*=\\s*\"[^\"]*\"", "");
                System.out.println("[XMI] DELETE attr: " + attrName);
            }
        } else if (action.startsWith("ADD CLASS")) {
            System.out.println("[XMI] ADD CLASS (skipped): " + action);
        } else if (action.startsWith("ADD ATTRIBUTE")) {
            Pattern p = Pattern.compile("ADD ATTRIBUTE\\s+([\\w:]+)", Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String fullAttr  = m.group(1);
                String attrName  = lastName(fullAttr);
                String className = fullAttr.contains("::") ? fullAttr.split("::")[0] : "";
                xml = injectDefaultAttribute(xml, className, attrName);
                System.out.println("[XMI] ADD ATTRIBUTE: " + className + "::" + attrName);
            }
        } else if (action.startsWith("ADD REFERENCE")) {
            System.out.println("[XMI] ADD REFERENCE (skipped): " + action);
        } else {
            System.out.println("[XMI] CHANGE/structural (no XMI edit): " + action);
        }

        return xml;
    }

    private String injectDefaultAttribute(String xml, String className, String attrName) {
        if (className == null || className.isBlank() || attrName == null || attrName.isBlank())
            return xml;
        String cnLower     = Character.toLowerCase(className.charAt(0)) + className.substring(1);
        String pluralLower = cnLower + "s";
        xml = injectOnTag(xml, Pattern.quote(pluralLower), attrName);
        xml = injectOnTag(xml, Pattern.quote(cnLower),     attrName);
        xml = injectOnTag(xml, Pattern.quote(className),   attrName);
        xml = injectOnTag(xml, "[a-zA-Z0-9_]+:" + Pattern.quote(className), attrName);
        xml = injectOnTag(xml, "[a-zA-Z0-9_]+:" + Pattern.quote(cnLower),   attrName);
        return xml;
    }

    private String injectOnTag(String xml, String tagPattern, String attrName) {
        Pattern      p  = Pattern.compile(
                "(<" + tagPattern + "\\b[^>]*)(/?>)", Pattern.CASE_INSENSITIVE);
        Matcher      m  = p.matcher(xml);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String tagStart = m.group(1);
            String close    = m.group(2);
            if (!Pattern.compile("\\b" + Pattern.quote(attrName) + "\\s*=")
                        .matcher(tagStart).find()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(
                        tagStart + " " + attrName + "=\"\"" + close));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String extractFirstToken(String action, int tokenIndex) {
        String[] parts = action.split("\\s+");
        if (parts.length > tokenIndex) {
            String tok = parts[tokenIndex];
            return tok.contains("|") ? tok.substring(0, tok.indexOf('|')).trim() : tok.trim();
        }
        return "";
    }

    private String lastName(String s) {
        if (s == null) return "";
        s = s.contains("|")  ? s.substring(0, s.indexOf('|')).trim()  : s.trim();
        s = s.contains("::") ? s.substring(s.lastIndexOf("::") + 2)   : s;
        return s.trim();
    }
}
'@

Write-Host ""
Write-Host "══════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  Tous les fichiers créés sans BOM !" -ForegroundColor Cyan
Write-Host "  Relance: mvn clean compile" -ForegroundColor Cyan
Write-Host "══════════════════════════════════════════" -ForegroundColor Cyan
Get-ChildItem "$TARGET\Xmi*.java" | Format-Table Name, Length
