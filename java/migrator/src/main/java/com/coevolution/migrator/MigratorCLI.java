package com.coevolution.migrator;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MigratorCLI {

    public static void main(String[] args) throws Exception {

        // Racine projet (contient le dossier "data")
        // Utilise des "/" pour éviter les soucis d'échappement de "\"
        String projectRoot = "C:/Users/maya mohammed/ecli/model-metamodel-coevolution5";

        String transDir = projectRoot + "/data/transformations";
        String xmiV1Dir = projectRoot + "/data/xmi-v1";
        String xmiV2Dir = projectRoot + "/data/xmi-v2";

        // Adapte si tes ecore sont ailleurs (sinon mets le bon chemin ici)
        String v1Ecore = projectRoot + "/data/ecore/university_complex_v1.ecore";
        String v2Ecore = projectRoot + "/data/ecore/university_complex_v2.ecore";

        new File(transDir).mkdirs();
        new File(xmiV2Dir).mkdirs();

        // Mets tes deltas ici (exemples)
        List<String> deltas = new ArrayList<>();
        deltas.add("DELETE ATTRIBUTE Person::name");
        deltas.add("DELETE ATTRIBUTE Person::age");
        deltas.add("DELETE ATTRIBUTE Person::address");
        deltas.add("ADD ATTRIBUTE Person::email");
        deltas.add("ADD ATTRIBUTE Person::birthYear");

        deltas.add("DELETE ATTRIBUTE Student::major");
        deltas.add("ADD ATTRIBUTE Student::program");

        deltas.add("DELETE ATTRIBUTE Professor::rank");
        deltas.add("DELETE ATTRIBUTE Professor::salary");
        deltas.add("ADD ATTRIBUTE Professor::officeNumber");

        deltas.add("DELETE ATTRIBUTE Department::budget");

        deltas.add("ADD ATTRIBUTE Course::courseName");
        deltas.add("ADD ATTRIBUTE Course::courseCode");

        deltas.add("ADD ATTRIBUTE University::city");
        deltas.add("ADD ATTRIBUTE University::foundedYear");
        deltas.add("DELETE ATTRIBUTE University::location");

        System.out.println("[CLI] transDir=" + transDir);
        System.out.println("[CLI] v1Ecore=" + v1Ecore);
        System.out.println("[CLI] v2Ecore=" + v2Ecore);
        System.out.println("[CLI] xmiV1Dir=" + xmiV1Dir);
        System.out.println("[CLI] xmiV2Dir=" + xmiV2Dir);
        System.out.println("[CLI] deltas=" + deltas.size());

        TransformationGenerator tg = new TransformationGenerator(transDir);
        TransformationGenerator.MigrationPlan plan =
                tg.generatePlan(v1Ecore, v2Ecore, "MIXED", 0.90, deltas);

        File[] xmiFiles = new File(xmiV1Dir).listFiles((d, n) -> n.toLowerCase().endsWith(".xmi"));
        if (xmiFiles == null || xmiFiles.length == 0) {
            System.err.println("[CLI] Aucun .xmi trouvé dans " + xmiV1Dir);
            System.exit(2);
        }

        List<File> list = Arrays.asList(xmiFiles);

        XmiTransformationRunner runner = new XmiTransformationRunner(xmiV2Dir);
        XmiMigrationResult res = runner.run(plan, list);

        System.out.println("[CLI] DONE: success=" + res.success + " failed=" + res.failed + " total=" + res.total);
    }
}