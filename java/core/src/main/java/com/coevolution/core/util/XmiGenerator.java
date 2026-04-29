package com.coevolution.core.util;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.*;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.*;

public class XmiGenerator {

    // ─────────────────────────────────────────────────────────
    //  CONSTANTES
    // ─────────────────────────────────────────────────────────
    private static final Random RNG = new Random(42);

    private static final String XMI_NS  = "http://www.omg.org/XMI";
    private static final String BASE_NS = "http://www.example.org/";

    private static final String[] NAMES = {
        "Youssef","Fatima","Mohammed","Khadija",
        "Amine","Nadia","Khalid","Samira",
        "Hassan","Zineb","Omar","Hasnaa",
        "Rachid","Loubna","Tariq","Meriem",
        "Soufiane","Imane","Hamza","Houda"
    };
    private static final String[] COMPANIES   = {
        "MarocTech","AtlasCorp","RifGroup","SaharaCo","OmegaSarl",
        "DeltaMaroc","AlphaGroup","BetaSolutions","GammaInc","SigmaServices"
    };
    private static final String[] DEPARTMENTS = {
        "Informatique","Finance","Marketing","Operations",
        "RessourcesHumaines","Commercial","Logistique","Juridique"
    };
    private static final String[] CITIES = {
        "Casablanca","Rabat","Fes","Marrakech","Agadir",
        "Tanger","Meknes","Oujda","Kenitra","Tetouan","Safi","BeniMellal"
    };
    private static final String[] HOSPITALS = {
        "HopitalCasablanca","CliniqueFes","HopitalRabat","CliniqueMarrakech",
        "HopitalAgadir","CliniqueTanger","HopitalMeknes","CliniqueSafi",
        "HopitalOujda","CliniqueBeniMellal"
    };
    private static final String[] DIAGNOSES  = {
        "Grippe","Diabete","Hypertension","Asthme","Fracture",
        "Infection","Allergie","Anemie","Migraine","Covid"
    };
    private static final String[] SPECIALTIES = {
        "Cardiologie","Neurologie","Pediatrie","Orthopedie","Dermatologie",
        "Oncologie","Gynecologie","Chirurgie","Radiologie"
    };
    private static final String[] COURSES = {
        "Mathematiques","Physique","Chimie","Biologie","Informatique",
        "Droit","Economie","Histoire","Philosophie","Langue"
    };
    private static final String[] PRODUCTS = {
        "Laptop","Telephone","Tablette","Camera","Casque",
        "Moniteur","Clavier","Souris","Imprimante","Disque_Dur"
    };
    private static final String[] STATUSES = {
        "ACTIF","INACTIF","EN_ATTENTE","FERME"
    };
    private static final String[] EMF_VALS = {
        "Alpha","Beta","Gamma","Delta","Epsilon"
    };

    // ═════════════════════════════════════════════════════════
    //  MODE 1 — MAIN : 250 fichiers hardcodés → data/domains/
    // ═════════════════════════════════════════════════════════
    public static void main(String[] args) {
        String base = "data/domains";

        System.out.println("==================================");
        System.out.println("   XMI Generator - Coevolution");
        System.out.println("   250 fichiers - 5 domaines");
        System.out.println("==================================\n");

        long start = System.currentTimeMillis();

        generateDomain("company",    base, 50);
        generateDomain("hospital",   base, 50);
        generateDomain("university", base, 50);
        generateDomain("ecommerce",  base, 50);
        generateDomain("bank",       base, 50);

        long end = System.currentTimeMillis();

        System.out.println("\n----------------------------------");
        verify(base);
        System.out.println("----------------------------------");
        System.out.println("Temps total : " + (end - start) + " ms");
        System.out.println("==================================");
    }

    // ═════════════════════════════════════════════════════════
    //  MODE 2 — generate() : appelé automatiquement par
    //  MainController.onApplyXmiAction() si data/domains vide
    // ═════════════════════════════════════════════════════════
    public static void generate(String v1EcorePath,
            String v2EcorePath,
            File   outputDir) throws Exception {
outputDir.mkdirs();
String base = outputDir.getAbsolutePath();

System.out.println("[XMI-AUTO] Génération automatique → " + base);
System.out.println("[XMI-AUTO] V1 = " + v1EcorePath);
System.out.println("[XMI-AUTO] V2 = " + v2EcorePath);

int perDomain = 10;
generateDomain("company",    base, perDomain);
generateDomain("hospital",   base, perDomain);
generateDomain("university", base, perDomain);
generateDomain("ecommerce",  base, perDomain);
generateDomain("bank",       base, perDomain);

int total = perDomain * 5;
System.out.println("[XMI-AUTO] Done → " + total + " fichiers générés dans " + base);
}
    // ─────────────────────────────────────────────────────────
    //  Génération par domaine → directement dans base/
    // ─────────────────────────────────────────────────────────
    private static void generateDomain(String domain, String base, int count) {
        ensureDir(base);
        for (int i = 1; i <= count; i++) {
            String path = String.format("%s/%s_%03d.xmi", base, domain, i);
            write(path, buildXml(domain, i));
        }
        System.out.printf("  %-12s -> %d fichiers OK%n", domain, count);
    }

    private static String buildXml(String domain, int i) {
        switch (domain) {
            case "company":    return buildCompany(i);
            case "hospital":   return buildHospital(i);
            case "university": return buildUniversity(i);
            case "ecommerce":  return buildEcommerce(i);
            case "bank":       return buildBank(i);
            default: throw new IllegalArgumentException("Unknown domain: " + domain);
        }
    }

    private static String buildCompany(int i) {
        StringBuilder sb = new StringBuilder();
        sb.append(xmlHeader());
        sb.append("<company:Company\n");
        sb.append(attr("xmi:version",    "2.0"));
        sb.append(attr("xmlns:xmi",       XMI_NS));
        sb.append(attr("xmlns:company",   BASE_NS + "company"));
        sb.append(attr("xmi:id",          "_company_" + i));
        sb.append(attr("name",            pick(COMPANIES) + "_" + i));
        sb.append(attr("location",        pick(CITIES)));
        sb.append(attr("employeeCount",   String.valueOf(10 + RNG.nextInt(990))));
        sb.append(">\n");
        sb.append("  <departments");
        sb.append(inlineAttr("xmi:id",  "_dept_" + i));
        sb.append(inlineAttr("name",    pick(DEPARTMENTS)));
        sb.append(inlineAttr("budget",  (50000 + RNG.nextInt(500000)) + ".0"));
        sb.append(">\n");
        sb.append("    <employees");
        sb.append(inlineAttr("xmi:id",  "_emp_" + i));
        sb.append(inlineAttr("name",    pick(NAMES)));
        sb.append(inlineAttr("salary",  (3000 + RNG.nextInt(8000)) + ".0"));
        sb.append(inlineAttr("age",     String.valueOf(22 + RNG.nextInt(38))));
        sb.append(inlineAttr("phone",   "+2126" + rndPhone()));
        sb.append("/>\n");
        sb.append("  </departments>\n");
        sb.append("</company:Company>\n");
        return sb.toString();
    }

    private static String buildHospital(int i) {
        StringBuilder sb = new StringBuilder();
        sb.append(xmlHeader());
        sb.append("<hospital:Hospital\n");
        sb.append(attr("xmi:version",    "2.0"));
        sb.append(attr("xmlns:xmi",       XMI_NS));
        sb.append(attr("xmlns:hospital",  BASE_NS + "hospital"));
        sb.append(attr("xmi:id",          "_hospital_" + i));
        sb.append(attr("name",            pick(HOSPITALS) + "_" + i));
        sb.append(attr("capacity",        String.valueOf(50 + RNG.nextInt(450))));
        sb.append(">\n");
        sb.append("  <wards");
        sb.append(inlineAttr("xmi:id", "_ward_" + i));
        sb.append(inlineAttr("name",   "Service_" + i));
        sb.append(inlineAttr("floor",  String.valueOf(1 + RNG.nextInt(6))));
        sb.append(">\n");
        sb.append("    <patients");
        sb.append(inlineAttr("xmi:id",    "_pat_" + i));
        sb.append(inlineAttr("name",      pick(NAMES)));
        sb.append(inlineAttr("diagnosis", pick(DIAGNOSES)));
        sb.append(inlineAttr("room",      String.valueOf(100 + RNG.nextInt(400))));
        sb.append(inlineAttr("phone",     "+2126" + rndPhone()));
        sb.append("/>\n");
        sb.append("    <doctors");
        sb.append(inlineAttr("xmi:id",    "_doc_" + i));
        sb.append(inlineAttr("name",      "Dr_" + pick(NAMES)));
        sb.append(inlineAttr("specialty", pick(SPECIALTIES)));
        sb.append(inlineAttr("yearsExp",  String.valueOf(1 + RNG.nextInt(30))));
        sb.append("/>\n");
        sb.append("  </wards>\n");
        sb.append("</hospital:Hospital>\n");
        return sb.toString();
    }

    private static String buildUniversity(int i) {
        StringBuilder sb = new StringBuilder();
        sb.append(xmlHeader());
        sb.append("<university:University\n");
        sb.append(attr("xmi:version",      "2.0"));
        sb.append(attr("xmlns:xmi",         XMI_NS));
        sb.append(attr("xmlns:university",  BASE_NS + "university"));
        sb.append(attr("xmi:id",            "_univ_" + i));
        sb.append(attr("name",              "Universite_" + pick(CITIES) + "_" + i));
        sb.append(attr("foundedYear",       String.valueOf(1950 + RNG.nextInt(70))));
        sb.append(">\n");
        sb.append("  <faculties");
        sb.append(inlineAttr("xmi:id", "_fac_" + i));
        sb.append(inlineAttr("name",   "Faculte_" + i));
        sb.append(">\n");
        sb.append("    <students");
        sb.append(inlineAttr("xmi:id",   "_stu_" + i));
        sb.append(inlineAttr("name",     pick(NAMES)));
        sb.append(inlineAttr("grade",    (10 + RNG.nextInt(10)) + ".0"));
        sb.append(inlineAttr("year",     String.valueOf(1 + RNG.nextInt(4))));
        sb.append(inlineAttr("credits",  String.valueOf(10 + RNG.nextInt(50))));
        sb.append("/>\n");
        sb.append("    <courses");
        sb.append(inlineAttr("xmi:id",   "_crs_" + i));
        sb.append(inlineAttr("title",    pick(COURSES)));
        sb.append(inlineAttr("credits",  String.valueOf(2 + RNG.nextInt(4))));
        sb.append(inlineAttr("semester", String.valueOf(1 + RNG.nextInt(2))));
        sb.append("/>\n");
        sb.append("  </faculties>\n");
        sb.append("</university:University>\n");
        return sb.toString();
    }

    private static String buildEcommerce(int i) {
        StringBuilder sb = new StringBuilder();
        sb.append(xmlHeader());
        sb.append("<ecommerce:Shop\n");
        sb.append(attr("xmi:version",     "2.0"));
        sb.append(attr("xmlns:xmi",        XMI_NS));
        sb.append(attr("xmlns:ecommerce",  BASE_NS + "ecommerce"));
        sb.append(attr("xmi:id",           "_shop_" + i));
        sb.append(attr("name",             "Boutique_" + pick(CITIES) + "_" + i));
        sb.append(attr("rating",           (1 + RNG.nextInt(5)) + ".0"));
        sb.append(">\n");
        sb.append("  <products");
        sb.append(inlineAttr("xmi:id",    "_prod_" + i));
        sb.append(inlineAttr("name",      pick(PRODUCTS) + "_" + i));
        sb.append(inlineAttr("price",     (50 + RNG.nextInt(5000)) + ".99"));
        sb.append(inlineAttr("weight",    (1  + RNG.nextInt(20))   + ".0"));
        sb.append(inlineAttr("stock",     String.valueOf(RNG.nextInt(500))));
        sb.append(inlineAttr("category",  "Electronique"));
        sb.append("/>\n");
        sb.append("  <orders");
        sb.append(inlineAttr("xmi:id",    "_ord_" + i));
        sb.append(inlineAttr("orderId",   "ORD_" + String.format("%04d", i)));
        sb.append(inlineAttr("total",     (100 + RNG.nextInt(10000)) + ".0"));
        sb.append(inlineAttr("status",    pick(STATUSES)));
        sb.append("/>\n");
        sb.append("</ecommerce:Shop>\n");
        return sb.toString();
    }

    private static String buildBank(int i) {
        StringBuilder sb = new StringBuilder();
        sb.append(xmlHeader());
        sb.append("<bank:Bank\n");
        sb.append(attr("xmi:version", "2.0"));
        sb.append(attr("xmlns:xmi",   XMI_NS));
        sb.append(attr("xmlns:bank",  BASE_NS + "bank"));
        sb.append(attr("xmi:id",      "_bank_" + i));
        sb.append(attr("name",        "BanqueMaroc_" + i));
        sb.append(attr("city",        pick(CITIES)));
        sb.append(">\n");
        sb.append("  <accounts");
        sb.append(inlineAttr("xmi:id",    "_acc_" + i));
        sb.append(inlineAttr("owner",     pick(NAMES) + "_" + i));
        sb.append(inlineAttr("balance",   (1000 + RNG.nextInt(100000)) + ".0"));
        sb.append(inlineAttr("rate",      (1 + RNG.nextInt(5)) + ".0"));
        sb.append(inlineAttr("status",    pick(STATUSES)));
        sb.append(inlineAttr("accountNr", "MA" + String.format("%010d", RNG.nextInt(1000000000))));
        sb.append("/>\n");
        sb.append("  <transactions");
        sb.append(inlineAttr("xmi:id",  "_tx_" + i));
        sb.append(inlineAttr("txId",    "TX_" + String.format("%06d", i)));
        sb.append(inlineAttr("amount",  (10 + RNG.nextInt(5000)) + ".0"));
        sb.append(inlineAttr("type",    RNG.nextBoolean() ? "CREDIT" : "DEBIT"));
        sb.append("/>\n");
        sb.append("</bank:Bank>\n");
        return sb.toString();
    }

    private static void verify(String base) {
        System.out.println("Verification :");
        String[] domains = {"company","hospital","university","ecommerce","bank"};
        int total = 0;
        for (String d : domains) {
            File dir = new File(base);
            File[] files = dir.listFiles((f, n) -> n.startsWith(d) && n.endsWith(".xmi"));
            int count = (files != null) ? files.length : 0;
            total += count;
            System.out.printf("  %-12s : %d/50 %s%n", d, count, count == 50 ? "OK" : "KO");
        }
        System.out.println();
        System.out.println("  TOTAL : " + total + "/250 " + (total == 250 ? "OK" : "KO"));
    }

    public static List<File> generateFromEcore(File ecoreFile,
                                               String outputDir,
                                               int count) throws Exception {
        new File(outputDir).mkdirs();

        ResourceSet rs = new ResourceSetImpl();
        rs.getResourceFactoryRegistry()
          .getExtensionToFactoryMap()
          .put("ecore", new XMIResourceFactoryImpl());
        rs.getResourceFactoryRegistry()
          .getExtensionToFactoryMap()
          .put("xmi",   new XMIResourceFactoryImpl());

        URI ecoreUri = URI.createFileURI(ecoreFile.getAbsolutePath());
        Resource ecoreRes = rs.getResource(ecoreUri, true);
        EPackage pkg = (EPackage) ecoreRes.getContents().get(0);
        EPackage.Registry.INSTANCE.put(pkg.getNsURI(), pkg);

        List<File> generated = new ArrayList<>();

        for (int i = 1; i <= count; i++) {
            URI xmiUri = URI.createFileURI(
                outputDir + File.separator + "model_" + i + ".xmi"
            );
            Resource xmiRes = rs.createResource(xmiUri);

            EObject root = createRandomInstance(pkg);
            if (root != null) xmiRes.getContents().add(root);

            Map<String, Object> opts = new HashMap<>();
            opts.put(org.eclipse.emf.ecore.xmi.XMLResource.OPTION_ENCODING, "UTF-8");
            xmiRes.save(opts);

            generated.add(new File(xmiUri.toFileString()));
            System.out.println("[XMI-GEN] " + i + "/" + count
                + " -> model_" + i + ".xmi");
        }

        System.out.println("[XMI-GEN] Done -> " + outputDir
            + " (" + generated.size() + " fichiers)");
        return generated;
    }

    private static EObject createRandomInstance(EPackage pkg) {
        List<EClass> classes = new ArrayList<>();
        for (EClassifier c : pkg.getEClassifiers()) {
            if (c instanceof EClass) {
                EClass ec = (EClass) c;
                if (!ec.isAbstract() && !ec.isInterface())
                    classes.add(ec);
            }
        }
        if (classes.isEmpty()) return null;

        Random rnd    = new Random();
        EClass chosen = classes.get(rnd.nextInt(classes.size()));
        EObject obj   = EcoreUtil.create(chosen);

        for (EStructuralFeature f : chosen.getEAllStructuralFeatures()) {
            if (!f.isChangeable() || f.isDerived()) continue;
            if (f instanceof EAttribute) {
                EAttribute attr = (EAttribute) f;
                String t = attr.getEAttributeType().getName();
                try {
                    if      (t.contains("String"))  obj.eSet(f, EMF_VALS[rnd.nextInt(EMF_VALS.length)] + rnd.nextInt(99));
                    else if (t.contains("Int"))      obj.eSet(f, rnd.nextInt(100));
                    else if (t.contains("Long"))     obj.eSet(f, (long) rnd.nextInt(9999));
                    else if (t.contains("Double"))   obj.eSet(f, rnd.nextDouble() * 100);
                    else if (t.contains("Float"))    obj.eSet(f, rnd.nextFloat()  * 100);
                    else if (t.contains("Boolean"))  obj.eSet(f, rnd.nextBoolean());
                } catch (Exception ignored) {}
            }
        }
        return obj;
    }

    private static String xmlHeader() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";
    }

    private static String attr(String key, String value) {
        return "    " + key + "=\"" + value + "\"\n";
    }

    private static String inlineAttr(String key, String value) {
        return " " + key + "=\"" + value + "\"";
    }

    private static String rndPhone() {
        return String.format("%08d", RNG.nextInt(100000000));
    }

    private static String pick(String[] arr) {
        return arr[RNG.nextInt(arr.length)];
    }

    private static void ensureDir(String path) {
        new File(path).mkdirs();
    }

    private static void write(String path, String content) {
        try (FileWriter fw = new FileWriter(path)) {
            fw.write(content);
        } catch (IOException e) {
            System.err.println("ERROR writing: " + path + " -> " + e.getMessage());
        }
    }
}