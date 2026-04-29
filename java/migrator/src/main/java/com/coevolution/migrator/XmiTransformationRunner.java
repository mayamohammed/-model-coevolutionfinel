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
        result.total = xmiFiles.size();

        long totalMs = 0;

        System.out.println("[XMI] actions count=" + plan.getActions().size());
for (String a : plan.getActions()) {
    System.out.println("[XMI] ACTION=" + a);
}

        for (File xmiFile : xmiFiles) {
            long start = System.currentTimeMillis();
            try {
                File resolvedFile = resolveXmiFile(xmiFile);

                if (!resolvedFile.exists()) {
                    result.failed++;
                    System.err.println("[XMI] failed: " + xmiFile.getName()
                            + " ? " + resolvedFile.getAbsolutePath());
                    totalMs += System.currentTimeMillis() - start;
                    continue;
                }

                String xml = Files.readString(resolvedFile.toPath(), StandardCharsets.UTF_8);

                // 1) Update nsURI to V2
                if (plan.getV2NsUri() != null && !plan.getV2NsUri().isBlank()) {
                    xml = updateNsUri(xml, plan.getV2NsUri());
                }

                // 2) Apply delta actions
                for (String action : plan.getActions()) {
                    xml = applyAction(xml, action);
                }

                File out = new File(outputDirPath, resolvedFile.getName());
                Files.writeString(out.toPath(), xml, StandardCharsets.UTF_8);
                result.success++;
                System.out.println("[XMI] done: " + resolvedFile.getName()
                        + " -> " + out.getAbsolutePath());

            } catch (Exception e) {
                result.failed++;
                System.err.println("[XMI] failed: " + xmiFile.getName() + " â€” " + e.getMessage());
                e.printStackTrace();
            }
            totalMs += System.currentTimeMillis() - start;
        }

        result.avgDurationMs = result.total > 0 ? totalMs / result.total : 0;
        System.out.println("[XMI] done: " + result.success + "/" + result.total);
        return result;
    }

    private File resolveXmiFile(File xmiFile) {
        if (xmiFile.exists()) return xmiFile;

        if (dataDir != null) {
            File candidate = new File(dataDir, xmiFile.getName());
            if (candidate.exists()) {
                System.out.println("[XMI] resolved: " + xmiFile.getName()
                        + " -> " + candidate.getAbsolutePath());
                return candidate;
            }
        }

        File candidate2 = new File(System.getProperty("user.dir"), xmiFile.getName());
        if (candidate2.exists()) return candidate2;

        File candidate3 = new File(System.getProperty("user.dir")
                + File.separator + "data", xmiFile.getName());
        if (candidate3.exists()) return candidate3;

        return xmiFile;
    }

    private String updateNsUri(String xml, String newNsUri) {
        Pattern pattern = Pattern.compile(
                "(xmlns:)([a-zA-Z0-9_]+)(\\s*=\\s*\")([^\"]+)(\")",
                Pattern.MULTILINE
        );
        Matcher matcher = pattern.matcher(xml);
        StringBuffer sb = new StringBuffer();

        while (matcher.find()) {
            String prefix = matcher.group(2);
            if (!prefix.equals("xmi") && !prefix.equals("xsi") && !prefix.equals("ecore")) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(
                        matcher.group(1) + prefix +
                                matcher.group(3) + newNsUri +
                                matcher.group(5)
                ));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String applyAction(String xml, String action) {
        if (action == null || action.isBlank()) return xml;

        // RENAME ATTRIBUTE
        if (action.startsWith("RENAME ATTRIBUTE")) {
            Pattern p = Pattern.compile(
                    "RENAME ATTRIBUTE\\s+([\\w:]+)\\s*->\\s*([\\w:]+)",
                    Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String oldAttr = lastName(m.group(1));
                String newAttr = lastName(m.group(2));
                xml = xml.replaceAll("(?<!\\w)(" + Pattern.quote(oldAttr) + ")\\s*=\\s*\"",
                        newAttr + "=\"");
                System.out.println("[XMI] RENAME attr: " + oldAttr + " â†’ " + newAttr);
            }
        }

        // RENAME CLASS
        else if (action.startsWith("RENAME CLASS")) {
            Pattern p = Pattern.compile(
                    "RENAME CLASS\\s+(\\w+)\\s*->\\s*(\\w+)",
                    Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(action);
            if (m.find()) {
                String oldCls = m.group(1);
                String newCls = m.group(2);

                xml = xml.replaceAll("<" + Pattern.quote(oldCls) + "(?=\\s|>|/>)", "<" + newCls);
                xml = xml.replaceAll("</" + Pattern.quote(oldCls) + ">", "</" + newCls + ">");
                xml = xml.replaceAll("(xsi:type\\s*=\\s*\"[^\"]*:)" + Pattern.quote(oldCls) + "\"",
                        "$1" + newCls + "\"");

                System.out.println("[XMI] RENAME class: " + oldCls + " â†’ " + newCls);
            }
        }

        // DELETE CLASS
        else if (action.startsWith("DELETE CLASS") || action.startsWith("REMOVE CLASS")) {
            String[] parts = action.split("\\s+");
            if (parts.length >= 3) {
                String cls = parts[2].replaceAll("\\|.*", "").trim();

                xml = xml.replaceAll("(?s)<" + Pattern.quote(cls) + "(\\s[^>]*)?>.*?</" + Pattern.quote(cls) + ">", "");
                xml = xml.replaceAll("<" + Pattern.quote(cls) + "(\\s[^>]*)?/>", "");

                System.out.println("[XMI] DELETE class: " + cls);
            }
        }

        // DELETE ATTRIBUTE
        else if (action.startsWith("DELETE ATTRIBUTE") || action.startsWith("REMOVE ATTRIBUTE")) {
            String[] parts = action.split("[\\s|]+");
            if (parts.length >= 3) {
                String attrName = lastName(parts[2]);
                xml = xml.replaceAll("\\s+" + Pattern.quote(attrName) + "\\s*=\\s*\"[^\"]*\"", "");
                System.out.println("[XMI] DELETE attr: " + attrName);
            }
        }

        // ADD CLASS
        else if (action.startsWith("ADD CLASS")) {
            System.out.println("[XMI] ADD CLASS (skipped â€” not in existing instances): " + action);
        }

        // ADD ATTRIBUTE  âœ… FIX IMPORTANT (plural + lowercase tags)
        else if (action.startsWith("ADD ATTRIBUTE")) {
            String[] parts = action.split("[\\s|]+");
            if (parts.length >= 3) {
                String fullAttr = parts[2];
                String attrName = lastName(fullAttr);
                String className = fullAttr.contains("::") ? fullAttr.split("::")[0] : "";

                xml = injectDefaultAttribute(xml, className, attrName);
                System.out.println("[XMI] ADD ATTRIBUTE default: " + className + "::" + attrName);
            }
        }

        // ADD REFERENCE
        else if (action.startsWith("ADD REFERENCE")) {
            System.out.println("[XMI] ADD REFERENCE (skipped): " + action);
        }

        // CHANGE ATTRIBUTE
        else if (action.startsWith("CHANGE ATTRIBUTE")) {
            System.out.println("[XMI] CHANGE ATTRIBUTE (no-op on values): " + action);
        }

        // CHANGE REFERENCE
        else if (action.startsWith("CHANGE REFERENCE")) {
            System.out.println("[XMI] CHANGE REFERENCE (structural â€” no XMI edit needed): " + action);
        }

        // CHANGE CLASS
        else if (action.startsWith("CHANGE CLASS")) {
            System.out.println("[XMI] CHANGE CLASS (structural â€” no XMI edit needed): " + action);
        }

        // CHANGE PACKAGE
        else if (action.startsWith("CHANGE PACKAGE")) {
            System.out.println("[XMI] CHANGE PACKAGE (nsURI already handled): " + action);
        }

        return xml;
    }

    // Injecte un attribut par dÃ©faut dans les Ã©lÃ©ments XMI.
    // IMPORTANT: tes tags sont souvent des rÃ©fÃ©rences au pluriel en minuscule (students, professors, courses, departments).
    private String injectDefaultAttribute(String xml, String className, String attrName) {
        if (className == null || className.isBlank() || attrName == null || attrName.isBlank()) return xml;

        // GÃ©nÃ¨re des candidats de tags: Professor -> professor -> professors
        String cnLower = className.substring(0, 1).toLowerCase() + className.substring(1);
        String pluralLower = cnLower + "s";

        // Tenter le format de tes XMI d'abord (pluriel minuscule)
        xml = injectOnTag(xml, pluralLower, attrName);
        // Puis singulier minuscule
        xml = injectOnTag(xml, cnLower, attrName);
        // Puis nom de classe tel quel (au cas oÃ¹)
        xml = injectOnTag(xml, className, attrName);

        return xml;
    }

    private String injectOnTag(String xml, String tagName, String attrName) {
        Pattern tagPattern = Pattern.compile(
                "(<" + Pattern.quote(tagName) + "\\b[^>]*)(/?>)",
                Pattern.CASE_INSENSITIVE);

        Matcher m = tagPattern.matcher(xml);
        StringBuffer sb = new StringBuffer();

        while (m.find()) {
            String tagStart = m.group(1);
            String close = m.group(2);

            // Ne pas injecter si dÃ©jÃ  prÃ©sent
            Pattern attrCheck = Pattern.compile("\\b" + Pattern.quote(attrName) + "\\s*=");
            if (!attrCheck.matcher(tagStart).find()) {
                String replacement = tagStart + " " + attrName + "=\"\"" + close;
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String lastName(String s) {
        if (s == null) return "";
        s = s.contains("|") ? s.substring(0, s.indexOf('|')).trim() : s.trim();
        return s.contains("::") ? s.substring(s.lastIndexOf("::") + 2).trim() : s.trim();
    }
}