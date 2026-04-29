package com.coevolution.migrator;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

public class App {
    public static void main(String[] args) throws Exception {
        String outputDir = args.length > 0 ? args[0] : "data/migration-output";
        new File(outputDir).mkdirs();

        // Tes fichiers XMI (adapte selon tes besoins)
        List<File> xmiFiles = Arrays.asList(
            new File("university_instance1_v1-3.xmi"),
            new File("department_instance1_v1.xmi"),
            new File("person_instance1_v1-2.xmi")
        );

        // Exemple MigrationPlan (généré par TransformationGenerator)
        TransformationGenerator tg = new TransformationGenerator("data/transformations");
        TransformationGenerator.MigrationPlan plan = tg.generatePlan(
            "university.ecore",  // V1 metamodel
            "university_v2.ecore", // V2 metamodel
            "add-class-migration", // label IA
            85.0, // confidence
            Arrays.asList("RENAME CLASS University -> NewUniversity") // deltas
        );

        XmiTransformationRunner runner = new XmiTransformationRunner(outputDir);
        XmiMigrationResult result = runner.run(plan, xmiFiles);
        
        System.out.println("Migration terminée : " + result.success + "/" + result.total);
    }
}