package com.coevolution.migrator;

import com.coevolution.migrator.TransformationGenerator.MigrationPlan;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class XmiTransformationRunnerDynamic {

    private final String outputDirPath;
    private String dataDir;
    private final EcoreModelIndex v1Index;
    private final EcoreModelIndex v2Index;

    public XmiTransformationRunnerDynamic(String outputDirPath, File v1Ecore, File v2Ecore) throws Exception {
        this.outputDirPath = outputDirPath;
        this.v1Index = new EcoreModelIndex(v1Ecore);
        this.v2Index = new EcoreModelIndex(v2Ecore);
        new File(outputDirPath).mkdirs();
    }

    public void setDataDir(String dataDir) {
        this.dataDir = dataDir;
    }

    public XmiMigrationResult run(MigrationPlan plan, List<File> xmiFiles) throws Exception {
        XmiMigrationResult result = new XmiMigrationResult();
        result.outputDir = outputDirPath;
        result.total = xmiFiles.size();

        List<String> renameAttrActions = new ArrayList<>();
        List<String> renameClassActions = new ArrayList<>();
        List<String> deleteActions = new ArrayList<>();
        List<String> addAttrActions = new ArrayList<>();
        List<String> addRefActions = new ArrayList<>();
        List<String> otherActions = new ArrayList<>();

        for (String action : plan.getActions()) {
            if (action == null || action.isBlank()) continue;
            String up = action.toUpperCase().trim();

            if (up.startsWith("RENAME ATTRIBUTE")) renameAttrActions.add(action);
            else if (up.startsWith("RENAME CLASS")) renameClassActions.add(action);
            else if (up.startsWith("DELETE") || up.startsWith("REMOVE")) deleteActions.add(action);
            else if (up.startsWith("ADD ATTRIBUTE")) addAttrActions.add(action);
            else if (up.startsWith("ADD REFERENCE")) addRefActions.add(action);
            else otherActions.add(action);
        }

        DynamicCopyRuleInferer inferer = new DynamicCopyRuleInferer();
        List<DynamicCopyRuleInferer.CopyRule> copyRules =
                inferer.infer(plan.getActions(), v1Index, v2Index);

        Set<String> protectedDeletes = new LinkedHashSet<>();
        for (DynamicCopyRuleInferer.CopyRule r : copyRules) {
            protectedDeletes.add(r.sourceClass + "::" + r.sourceAttr);
            System.out.println("[XMI-DYN] COPY RULE = " + r);
        }

        for (File xmiFile : xmiFiles) {
            try {
                File resolved = resolveXmiFile(xmiFile);
                if (resolved == null || !resolved.exists()) continue;

                String rawXml = Files.readString(resolved.toPath(), StandardCharsets.UTF_8);
                Document doc = parseXmlString(rawXml);

                if (plan.getV2NsUri() != null && !plan.getV2NsUri().isBlank()) {
                    updateNsUriInDom(doc, plan.getV2NsUri());
                }

                copyValuesBeforeDelete(doc, copyRules);

                for (String action : renameAttrActions) applyRenameAttribute(doc, action);
                for (String action : addAttrActions) applyAddAttribute(doc, action);
                for (String action : addRefActions) applyAddReference(doc, action);
                for (String action : deleteActions) applyDeleteAttribute(doc, action, protectedDeletes);
                for (String action : renameClassActions) applyRenameClass(doc, action);
                for (String action : otherActions) applyOtherAction(doc, action);

                File out = new File(outputDirPath, buildOutputName(resolved.getName()));
                writeDocument(doc, out);
                result.success++;

            } catch (Exception e) {
                result.failed++;
                System.err.println("[XMI-DYN] FAILED: " + xmiFile.getName() + " - " + e.getMessage());
            }
        }

        return result;
    }

    private void copyValuesBeforeDelete(Document doc, List<DynamicCopyRuleInferer.CopyRule> rules) {
        for (DynamicCopyRuleInferer.CopyRule r : rules) {
            for (Element el : findElementsForClass(doc, r.sourceClass)) {
                if (el.hasAttribute(r.sourceAttr)) {
                    String value = el.getAttribute(r.sourceAttr);
                    if (value != null && !value.isBlank()) {
                        if (!el.hasAttribute(r.targetAttr) || el.getAttribute(r.targetAttr).isBlank()) {
                            el.setAttribute(r.targetAttr, value);
                        }
                    }
                }
            }
        }
    }

    private List<Element> findElementsForClass(Document doc, String className) {
        List<Element> result = new ArrayList<>();
        if (className == null || className.isBlank()) return result;

        NodeList all = doc.getElementsByTagName("*");
        String lower = className.toLowerCase();
        String pluralS = lower + "s";
        String pluralY = lower.endsWith("y")
                ? lower.substring(0, lower.length() - 1) + "ies"
                : pluralS;

        for (int i = 0; i < all.getLength(); i++) {
            if (!(all.item(i) instanceof Element)) continue;

            Element el = (Element) all.item(i);
            String local = el.getLocalName();
            String tag = (local != null && !local.isBlank()) ? local : el.getTagName();
            String simple = tag.contains(":") ? tag.substring(tag.indexOf(':') + 1) : tag;
            String simpleLower = simple.toLowerCase();

            if (simple.equals(className)
                    || simple.equalsIgnoreCase(className)
                    || simpleLower.equals(pluralS)
                    || simpleLower.equals(pluralY)) {
                result.add(el);
                continue;
            }

            if (el.hasAttribute("xmi:type")) {
                String type = el.getAttribute("xmi:type");
                String typeSimple = type.contains(":") ? type.substring(type.indexOf(':') + 1) : type;
                if (typeSimple.equals(className) || typeSimple.equalsIgnoreCase(className)) {
                    result.add(el);
                }
            }
        }

        return result;
    }

    private void updateNsUriInDom(Document doc, String newNsUri) {
        Element root = doc.getDocumentElement();
        if (root == null) return;

        NamedNodeMap attrs = root.getAttributes();
        for (int i = 0; i < attrs.getLength(); i++) {
            Node a = attrs.item(i);
            if (a.getNodeName().startsWith("xmlns:")) {
                String val = a.getNodeValue();
                if (!val.contains("eclipse.org")
                        && !val.contains("w3.org")
                        && !val.contains("omg.org")) {
                    a.setNodeValue(newNsUri);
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

        String oldA = m.group(1).trim();
        String newA = m.group(2).trim();

        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            if (!(all.item(i) instanceof Element)) continue;

            Element el = (Element) all.item(i);
            if (el.hasAttribute(oldA)) {
                String val = el.getAttribute(oldA);
                el.removeAttribute(oldA);
                if (!el.hasAttribute(newA) || el.getAttribute(newA).isBlank()) {
                    el.setAttribute(newA, val);
                }
            }
        }
    }

    private void applyAddAttribute(Document doc, String action) {
        Pattern p = Pattern.compile(
                "ADD\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;

        String cls = m.group(1).trim();
        String attr = m.group(2).trim();

        for (Element el : findElementsForClass(doc, cls)) {
            if (!el.hasAttribute(attr)) {
                el.setAttribute(attr, "");
            }
        }
    }

    private void applyAddReference(Document doc, String action) {
        System.out.println("[XMI-DYN] ADD REFERENCE skipped: " + action);
    }

    private void applyDeleteAttribute(Document doc, String action, Set<String> protectedDeletes) {
        Pattern p = Pattern.compile(
                "(?:DELETE|REMOVE)\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(action);
        if (!m.find()) return;

        String cls = m.group(1).trim();
        String attr = m.group(2).trim();

        for (Element el : findElementsForClass(doc, cls)) {
            if (el.hasAttribute(attr)) {
                el.removeAttribute(attr);
                System.out.println("[XMI-DYN] DELETE ATTRIBUTE applied: " + cls + "::" + attr);
            }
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
            if (!(all.item(i) instanceof Element)) continue;
            Element el = (Element) all.item(i);
            String local = el.getLocalName() != null ? el.getLocalName() : el.getTagName();
            String simple = local.contains(":") ? local.substring(local.indexOf(':') + 1) : local;
            if (simple.equalsIgnoreCase(oldClass)) {
                toRename.add(el);
            }
        }

        for (Element oldEl : toRename) {
            String nsUri = oldEl.getNamespaceURI();
            String prefix = oldEl.getPrefix();
            String qName = (prefix != null ? prefix + ":" : "") + newClass;

            Element newEl = nsUri != null
                    ? doc.createElementNS(nsUri, qName)
                    : doc.createElement(newClass);

            NamedNodeMap attrs = oldEl.getAttributes();
            for (int i = 0; i < attrs.getLength(); i++) {
                Node a = attrs.item(i);
                if (a.getNamespaceURI() != null) {
                    newEl.setAttributeNS(a.getNamespaceURI(), a.getNodeName(), a.getNodeValue());
                } else {
                    newEl.setAttribute(a.getNodeName(), a.getNodeValue());
                }
            }

            while (oldEl.getFirstChild() != null) {
                newEl.appendChild(oldEl.getFirstChild());
            }

            oldEl.getParentNode().replaceChild(newEl, oldEl);
        }
    }

    private void applyOtherAction(Document doc, String action) {
        System.out.println("[XMI-DYN] OTHER action skipped: " + action);
    }

    private Document parseXmlString(String xml) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        try {
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        } catch (Exception ignored) {
        }

        DocumentBuilder db = dbf.newDocumentBuilder();
        return db.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private void writeDocument(Document doc, File outFile) throws Exception {
        TransformerFactory tf = TransformerFactory.newInstance();
        try {
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        } catch (Exception ignored) {
        }
        try {
            tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        } catch (Exception ignored) {
        }

        Transformer transformer = tf.newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.setOutputProperty(OutputKeys.METHOD, "xml");
        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");

        try {
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
        } catch (Exception ignored) {
        }

        try (OutputStream os = new FileOutputStream(outFile);
             Writer writer = new OutputStreamWriter(os, StandardCharsets.UTF_8)) {
            transformer.transform(new DOMSource(doc), new StreamResult(writer));
        }
    }

    private String buildOutputName(String inputName) {
        if (inputName.endsWith("_v1.xmi")) {
            return inputName.replace("_v1.xmi", "_v2.xmi");
        }
        if (inputName.endsWith(".xmi")) {
            return inputName.substring(0, inputName.length() - 4) + "_v2.xmi";
        }
        return inputName + "_v2.xmi";
    }

    private File resolveXmiFile(File xmiFile) {
        if (xmiFile.exists()) return xmiFile;

        if (dataDir != null) {
            File c = new File(dataDir, xmiFile.getName());
            if (c.exists()) return c;
        }

        return xmiFile;
    }
}

