package com.coevolution.migrator;

import com.coevolution.migrator.TransformationGenerator.MigrationPlan;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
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

    private static class CopyRule {
        final String className;
        final String srcAttr;
        final String dstAttr;

        CopyRule(String className, String srcAttr, String dstAttr) {
            this.className = className;
            this.srcAttr   = srcAttr;
            this.dstAttr   = dstAttr;
        }

        @Override
        public String toString() {
            return className + "::" + srcAttr + " -> " + dstAttr;
        }
    }

    public XmiMigrationResult run(MigrationPlan plan, List<File> xmiFiles) throws Exception {
        XmiMigrationResult result = new XmiMigrationResult();
        result.outputDir = outputDirPath;
        result.total     = xmiFiles.size();
        long totalMs     = 0L;

        cleanOutputDir();

        System.out.println("[XMI] Starting migration â€” " + xmiFiles.size() + " file(s)");
        for (String a : plan.getActions()) {
            System.out.println("[XMI]   ACTION = " + a);
        }

        List<String> renameAttrActions  = new ArrayList<>();
        List<String> renameClassActions = new ArrayList<>();
        List<String> deleteActions      = new ArrayList<>();
        List<String> addAttrActions     = new ArrayList<>();
        List<String> otherActions       = new ArrayList<>();

        for (String action : plan.getActions()) {
            if (action == null || action.trim().isEmpty()) continue;
            String up = action.toUpperCase().trim();
            if      (up.startsWith("RENAME ATTRIBUTE")) renameAttrActions.add(action);
            else if (up.startsWith("RENAME CLASS"))     renameClassActions.add(action);
            else if (up.startsWith("DELETE") || up.startsWith("REMOVE")) deleteActions.add(action);
            else if (up.startsWith("ADD ATTRIBUTE") || up.startsWith("ADD REFERENCE")) addAttrActions.add(action);
            else otherActions.add(action);
        }

        List<CopyRule> copyRules = inferCopyRules(plan.getActions());
        for (CopyRule r : copyRules) {
            System.out.println("[XMI] COPY RULE: " + r);
        }

        logDroppedAttributes(plan.getActions(), copyRules);

        String v2NsUri = plan.getV2NsUri();

        for (File xmiFile : xmiFiles) {
            long start   = System.currentTimeMillis();
            File outFile = null;

            try {
                File resolved = resolveXmiFile(xmiFile);
                if (resolved == null || !resolved.exists()) {
                    long dur = System.currentTimeMillis() - start;
                    result.failed++;
                    result.fileResults.add(new XmiMigrationResult.FileResult(
                            xmiFile.getAbsolutePath(), null, false, "File not found", dur));
                    totalMs += dur;
                    continue;
                }

                String rawXml = readFile(resolved);

                if (v2NsUri != null && !v2NsUri.trim().isEmpty()) {
                    rawXml = updateNsUriInText(rawXml, v2NsUri);
                }

                Document doc = parseXmlString(rawXml);

                copyValuesBeforeDelete(doc, copyRules);

                for (String action : renameAttrActions)  applyRenameAttribute(doc, action);
                for (String action : addAttrActions)     applyAddAttribute(doc, action);
                for (String action : deleteActions)      applyDeleteAttribute(doc, action);
                for (String action : renameClassActions) applyRenameClass(doc, action);
                for (String action : otherActions)       applyOtherAction(doc, action);

                String outName = buildOutputName(resolved.getName());
                outFile = new File(outputDirPath, outName);
                writeDocument(doc, outFile);

                long dur = System.currentTimeMillis() - start;
                result.success++;
                result.fileResults.add(new XmiMigrationResult.FileResult(
                        resolved.getAbsolutePath(), outFile.getAbsolutePath(), true, null, dur));
                System.out.println("[XMI] OK: " + resolved.getName() + " -> " + outFile.getName());

            } catch (Exception e) {
                long dur = System.currentTimeMillis() - start;
                result.failed++;
                result.fileResults.add(new XmiMigrationResult.FileResult(
                        xmiFile.getAbsolutePath(),
                        outFile != null ? outFile.getAbsolutePath() : null,
                        false, e.getMessage(), dur));
                System.err.println("[XMI] FAILED: " + xmiFile.getName() + " - " + e.getMessage());
            }

            totalMs += System.currentTimeMillis() - start;
        }

        result.avgDurationMs = result.total > 0 ? totalMs / result.total : 0L;
        System.out.println("[XMI] Done: " + result.success + "/" + result.total + " succeeded.");
        return result;
    }

    private void cleanOutputDir() {
        File outDir = new File(outputDirPath);
        if (!outDir.exists()) return;
        File[] old = outDir.listFiles((dir, name) ->
                name.endsWith("_v2.xmi") || name.endsWith("_v1_v2.xmi"));
        if (old != null) {
            for (File f : old) {
                f.delete();
                System.out.println("[XMI] Cleaned old file: " + f.getName());
            }
        }
    }

    private String updateNsUriInText(String xml, String newNsUri) {
        Pattern p = Pattern.compile("(xmlns:[a-zA-Z][a-zA-Z0-9_]*)\\s*=\\s*\"([^\"]+)\"");
        Matcher m = p.matcher(xml);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String attrName = m.group(1);
            String attrVal  = m.group(2);
            boolean isSystem = attrName.equals("xmlns:xmi")
                    || attrName.equals("xmlns:xsi")
                    || attrName.equals("xmlns:ecore");
            boolean isProjectNs = !attrVal.contains("eclipse.org")
                    && !attrVal.contains("w3.org")
                    && !attrVal.contains("omg.org");
            if (!isSystem && isProjectNs) {
                m.appendReplacement(sb,
                        Matcher.quoteReplacement(attrName + "=\"" + newNsUri + "\""));
                System.out.println("[XMI] NS updated: " + attrName + " = " + newNsUri);
            } else {
                m.appendReplacement(sb, Matcher.quoteReplacement(m.group(0)));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private List<CopyRule> inferCopyRules(List<String> actions) {
        List<CopyRule> rules = new ArrayList<>();
        Set<String> alreadyMapped = new HashSet<>();

        Pattern renameP = Pattern.compile(
                "RENAME\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)\\s*->\\s*(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Pattern renameP2 = Pattern.compile(
                "RENAME\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)\\s*->\\s*(\\w+)",
                Pattern.CASE_INSENSITIVE);

        for (String action : actions) {
            Matcher m = renameP.matcher(action);
            if (m.find()) {
                String cls = m.group(1).trim(); String src = m.group(2).trim();
                String dst = m.group(4).trim();
                rules.add(new CopyRule(cls, src, dst));
                alreadyMapped.add(cls + "::" + src);
                continue;
            }
            Matcher m2 = renameP2.matcher(action);
            if (m2.find()) {
                String cls = m2.group(1).trim(); String src = m2.group(2).trim();
                String dst = m2.group(3).trim();
                rules.add(new CopyRule(cls, src, dst));
                alreadyMapped.add(cls + "::" + src);
            }
        }

        Map<String, List<String>> deleted = extractDeletedAttributes(actions);
        Map<String, List<String>> added   = extractAddedAttributes(actions);

        Map<String, List<String>> parentAdded = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : added.entrySet()) {
            if (!deleted.containsKey(entry.getKey())) {
                parentAdded.put(entry.getKey(), entry.getValue());
            }
        }

        for (Map.Entry<String, List<String>> entry : deleted.entrySet()) {
            String cls = entry.getKey();
            for (String srcAttr : entry.getValue()) {
                if (alreadyMapped.contains(cls + "::" + srcAttr)) continue;

                List<String> directCandidates = added.containsKey(cls)
                        ? new ArrayList<>(added.get(cls)) : new ArrayList<String>();

                List<String> parentCandidates = new ArrayList<>();
                for (Map.Entry<String, List<String>> pe : parentAdded.entrySet()) {
                    if (isLikelySuperClass(pe.getKey(), cls)) {
                        parentCandidates.addAll(pe.getValue());
                    }
                }

                List<String> allCandidates = new ArrayList<>(directCandidates);
                for (String pc : parentCandidates) {
                    if (!allCandidates.contains(pc)) allCandidates.add(pc);
                }

                String best = findBestMatch(srcAttr, allCandidates);
                if (best != null) {
                    rules.add(new CopyRule(cls, srcAttr, best));
                    alreadyMapped.add(cls + "::" + srcAttr);
                    System.out.println("[XMI] INFERRED COPY: "
                            + cls + "::" + srcAttr + " -> " + best);
                }
            }
        }

        return rules;
    }

    private void logDroppedAttributes(List<String> actions, List<CopyRule> rules) {
        Set<String> mapped = new HashSet<>();
        for (CopyRule r : rules) mapped.add(r.className + "::" + r.srcAttr);
        Map<String, List<String>> deleted = extractDeletedAttributes(actions);
        for (Map.Entry<String, List<String>> entry : deleted.entrySet()) {
            for (String attr : entry.getValue()) {
                String key = entry.getKey() + "::" + attr;
                if (!mapped.contains(key)) {
                    System.out.println("[XMI] DROPPED (no target in V2): " + key);
                }
            }
        }
    }

    private boolean isLikelySuperClass(String parentCls, String childCls) {
        if (parentCls == null || childCls == null) return false;
        String p = parentCls.toLowerCase();
        String c = childCls.toLowerCase();
        boolean parentIsEntity = p.contains("room")     || p.contains("building")
                || p.contains("course")   || p.contains("module")
                || p.contains("hospital") || p.contains("school")
                || p.contains("library")  || p.contains("department");
        if (parentIsEntity) return false;
        if (parentCls.length() < childCls.length()) return true;
        if (c.contains(p)) return true;
        boolean parentIsAbstract = p.contains("person") || p.contains("user")
                || p.contains("entity")   || p.contains("base")
                || p.contains("abstract") || p.contains("object")
                || p.contains("item")     || p.contains("element")
                || p.contains("node")     || p.contains("member")
                || p.contains("actor")    || p.contains("agent")
                || p.contains("subject")  || p.contains("principal");
        return parentIsAbstract;
    }

    private String findBestMatch(String src, List<String> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;
        String normSrc = normalize(src);
        String best      = null;
        int    bestScore = Integer.MAX_VALUE;

        for (String c : candidates) {
            String normC = normalize(c);
            int score = levenshtein(normSrc, normC);
            if (normSrc.equals(normC))                              score -= 8;
            if (normSrc.length() > 2 && normC.contains(normSrc))   score -= 4;
            if (normC.length() > 2   && normSrc.contains(normC))   score -= 4;
            int minLen = Math.min(normSrc.length(), normC.length());
            if (minLen >= 3 && normSrc.substring(0,3).equals(normC.substring(0,3)))
                score -= 2;
            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }

        if (best == null) return null;
        double normalizedDist = (double) bestScore / Math.max(normSrc.length(), 1);
        boolean strongMatch   = bestScore <= 0;
        boolean closeMatch    = normalizedDist <= 0.3 && bestScore <= 3;
        return (strongMatch || closeMatch) ? best : null;
    }

    private void copyValuesBeforeDelete(Document doc, List<CopyRule> rules) {
        for (CopyRule rule : rules) {
            for (Element el : findElementsForClass(doc, rule.className)) {
                if (el.hasAttribute(rule.srcAttr)) {
                    String value      = el.getAttribute(rule.srcAttr);
                    String currentDst = el.hasAttribute(rule.dstAttr)
                            ? el.getAttribute(rule.dstAttr) : "";
                    if (value != null && !value.trim().isEmpty()
                            && currentDst.trim().isEmpty()) {
                        el.setAttribute(rule.dstAttr, value);
                        System.out.println("[XMI] COPY VALUE: " + rule.className
                                + "::" + rule.srcAttr + "=\"" + value
                                + "\" -> " + rule.dstAttr);
                    }
                }
            }
        }
    }

    private void applyRenameAttribute(Document doc, String action) {
        Pattern p = Pattern.compile(
                "RENAME\\s+ATTRIBUTE\\s+(?:\\w+::)?(\\w+)\\s*->\\s*(?:\\w+::)?(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;
        String oldAttr = m.group(1).trim();
        String newAttr = m.group(2).trim();
        if (oldAttr.equals(newAttr)) return;
        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            if (all.item(i) instanceof Element) {
                Element el = (Element) all.item(i);
                if (el.hasAttribute(oldAttr)) {
                    String val = el.getAttribute(oldAttr);
                    el.removeAttribute(oldAttr);
                    if (!el.hasAttribute(newAttr) || el.getAttribute(newAttr).trim().isEmpty())
                        el.setAttribute(newAttr, val);
                }
            }
        }
    }

    private void applyAddAttribute(Document doc, String action) {
        Pattern p = Pattern.compile(
                "ADD\\s+(?:ATTRIBUTE|REFERENCE)\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;
        String cls  = m.group(1).trim();
        String attr = m.group(2).trim();
        for (Element el : findElementsForClass(doc, cls)) {
            if (!el.hasAttribute(attr)) el.setAttribute(attr, "");
        }
    }

    private void applyDeleteAttribute(Document doc, String action) {
        Pattern p = Pattern.compile(
                "(?:DELETE|REMOVE)\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;
        String cls  = m.group(1).trim();
        String attr = m.group(2).trim();
        for (Element el : findElementsForClass(doc, cls)) {
            el.removeAttribute(attr);
        }
    }

    private void applyRenameClass(Document doc, String action) {
        Pattern p = Pattern.compile(
                "RENAME\\s+CLASS\\s+(\\w+)\\s*->\\s*(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;
        String oldClass = m.group(1).trim();
        String newClass = m.group(2).trim();
        List<Element> toRename = new ArrayList<>();
        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            if (all.item(i) instanceof Element) {
                Element el    = (Element) all.item(i);
                String tag    = el.getTagName();
                String simple = tag.contains(":") ? tag.substring(tag.indexOf(':') + 1) : tag;
                if (simple.equalsIgnoreCase(oldClass)) toRename.add(el);
            }
        }
        for (Element oldEl : toRename) {
            String prefix = oldEl.getTagName().contains(":")
                    ? oldEl.getTagName().substring(0, oldEl.getTagName().indexOf(':') + 1) : "";
            Element newEl = doc.createElement(prefix + newClass);
            for (int i = 0; i < oldEl.getAttributes().getLength(); i++) {
                newEl.setAttribute(
                        oldEl.getAttributes().item(i).getNodeName(),
                        oldEl.getAttributes().item(i).getNodeValue());
            }
            while (oldEl.getFirstChild() != null) newEl.appendChild(oldEl.getFirstChild());
            oldEl.getParentNode().replaceChild(newEl, oldEl);
        }
    }

    private void applyOtherAction(Document doc, String action) {
        System.out.println("[XMI] OTHER action (not applied to XMI): " + action);
    }

    private List<Element> findElementsForClass(Document doc, String className) {
        List<Element> result = new ArrayList<>();
        if (className == null || className.trim().isEmpty()) return result;
        for (String tag : candidateTagNames(className)) {
            NodeList list = doc.getElementsByTagName(tag);
            for (int i = 0; i < list.getLength(); i++) {
                if (list.item(i) instanceof Element) result.add((Element) list.item(i));
            }
        }
        return result;
    }

    private List<String> candidateTagNames(String className) {
        List<String> names = new ArrayList<>();
        String lower = Character.toLowerCase(className.charAt(0)) + className.substring(1);
        names.add(className);
        names.add(lower);
        names.add(lower + "s");
        String[] prefixes = {"hospital", "university", "library", "school",
                             "company", "project", "system", "app"};
        for (String prefix : prefixes) {
            names.add(prefix + ":" + className);
            names.add(prefix + ":" + lower);
        }
        return names;
    }

    private Map<String, List<String>> extractDeletedAttributes(List<String> actions) {
        Map<String, List<String>> map = new LinkedHashMap<>();
        Pattern p = Pattern.compile(
                "(?:DELETE|REMOVE)\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        for (String a : actions) {
            Matcher m = p.matcher(a);
            if (m.find()) {
                String cls = m.group(1).trim(); String attr = m.group(2).trim();
                if (!map.containsKey(cls)) map.put(cls, new ArrayList<>());
                map.get(cls).add(attr);
            }
        }
        return map;
    }

    private Map<String, List<String>> extractAddedAttributes(List<String> actions) {
        Map<String, List<String>> map = new LinkedHashMap<>();
        Pattern p = Pattern.compile(
                "ADD\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        for (String a : actions) {
            Matcher m = p.matcher(a);
            if (m.find()) {
                String cls = m.group(1).trim(); String attr = m.group(2).trim();
                if (!map.containsKey(cls)) map.put(cls, new ArrayList<>());
                map.get(cls).add(attr);
            }
        }
        return map;
    }

    private String normalize(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) dp[i][0] = i;
        for (int j = 0; j <= n; j++) dp[0][j] = j;
        for (int i = 1; i <= m; i++) {
            for (int j = 1; j <= n; j++) {
                int cost = a.charAt(i-1) == b.charAt(j-1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i-1][j]+1, dp[i][j-1]+1), dp[i-1][j-1]+cost);
            }
        }
        return dp[m][n];
    }

    private String readFile(File f) throws IOException {
        return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
    }

    private String buildOutputName(String inputName) {
        if (inputName == null || inputName.trim().isEmpty()) return "migrated_v2.xmi";
        if (inputName.endsWith("_v1.xmi")) return inputName.replace("_v1.xmi", "_v2.xmi");
        if (inputName.endsWith(".xmi"))
            return inputName.substring(0, inputName.length()-4) + "_v2.xmi";
        return inputName + "_v2.xmi";
    }

    private File resolveXmiFile(File xmiFile) {
        if (xmiFile != null && xmiFile.exists()) return xmiFile;
        if (xmiFile != null && dataDir != null) {
            File alt = new File(dataDir, xmiFile.getName());
            if (alt.exists()) return alt;
        }
        return xmiFile;
    }

    private Document parseXmlString(String xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        try { dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); }
        catch (Exception ignored) {}
        DocumentBuilder db = dbf.newDocumentBuilder();
        Document doc = db.parse(
                new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        doc.getDocumentElement().normalize();
        return doc;
    }

    private void writeDocument(Document doc, File outFile) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        try { tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); } catch (Exception ignored) {}
        try { tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, ""); } catch (Exception ignored) {}
        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.METHOD, "xml");
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
        try { transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2"); }
        catch (Exception ignored) {}
        transformer.transform(new DOMSource(doc), new StreamResult(outFile));
    }
}

