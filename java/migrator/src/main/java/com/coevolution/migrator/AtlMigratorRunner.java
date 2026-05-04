package com.coevolution.migrator;

import java.io.File;
import java.util.Collections;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.Resource.Factory;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.xmi.impl.EcoreResourceFactoryImpl;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;
import org.eclipse.m2m.atl.emftvm.EmftvmFactory;
import org.eclipse.m2m.atl.emftvm.ExecEnv;
import org.eclipse.m2m.atl.emftvm.Metamodel;
import org.eclipse.m2m.atl.emftvm.Model;
import org.eclipse.m2m.atl.emftvm.util.DefaultModuleResolverFactory;
import org.eclipse.m2m.atl.emftvm.util.EMFTVMUtil;

import org.eclipse.m2m.atl.emftvm.util.DefaultModuleResolver;
import org.eclipse.m2m.atl.emftvm.util.DefaultModuleResolver;
import org.eclipse.m2m.atl.emftvm.util.ModuleResolver;

public class AtlMigratorRunner {

    public static void runAtl(String moduleName,
                              String moduleFolder,
                              String sourceEcorePath,
                              String targetEcorePath,
                              String sourceXmiPath,
                              String outputXmiPath,
                              String sourceAlias,
                              String targetAlias) throws Exception {

        System.out.println("[ATL] Starting EMFTVM migration...");
        System.out.println("[ATL] Module      : " + moduleName);
        System.out.println("[ATL] Folder      : " + moduleFolder);
        System.out.println("[ATL] Source MM   : " + sourceEcorePath);
        System.out.println("[ATL] Target MM   : " + targetEcorePath);
        System.out.println("[ATL] Source XMI  : " + sourceXmiPath);
        System.out.println("[ATL] Output XMI  : " + outputXmiPath);

        Resource.Factory.Registry.INSTANCE.getExtensionToFactoryMap()
                .put("ecore", new EcoreResourceFactoryImpl());
        Resource.Factory.Registry.INSTANCE.getExtensionToFactoryMap()
                .put(Resource.Factory.Registry.DEFAULT_EXTENSION, new XMIResourceFactoryImpl());
        Resource.Factory.Registry.INSTANCE.getExtensionToFactoryMap()
                .put("xmi", new XMIResourceFactoryImpl());

        ResourceSet rs = new ResourceSetImpl();

        Resource srcMmRes = rs.getResource(URI.createFileURI(new File(sourceEcorePath).getAbsolutePath()), true);
        Resource tgtMmRes = rs.getResource(URI.createFileURI(new File(targetEcorePath).getAbsolutePath()), true);

        Metamodel inMetaModel = EmftvmFactory.eINSTANCE.createMetamodel();
        inMetaModel.setResource(srcMmRes);

        Metamodel outMetaModel = EmftvmFactory.eINSTANCE.createMetamodel();
        outMetaModel.setResource(tgtMmRes);

        Resource inModelRes = rs.getResource(URI.createFileURI(new File(sourceXmiPath).getAbsolutePath()), true);
        Model inModel = EmftvmFactory.eINSTANCE.createModel();
        inModel.setResource(inModelRes);

        Resource outModelRes = rs.createResource(URI.createFileURI(new File(outputXmiPath).getAbsolutePath()));
        Model outModel = EmftvmFactory.eINSTANCE.createModel();
        outModel.setResource(outModelRes);

        ExecEnv env = EmftvmFactory.eINSTANCE.createExecEnv();
        env.registerMetaModel(sourceAlias, inMetaModel);
        env.registerMetaModel(targetAlias, outMetaModel);
        env.registerInputModel("IN", inModel);
        env.registerOutputModel("OUT", outModel);

        ResourceSet moduleRS = new ResourceSetImpl();
        moduleRS.getResourceFactoryRegistry().getExtensionToFactoryMap()
                .put(Resource.Factory.Registry.DEFAULT_EXTENSION, new XMIResourceFactoryImpl());

        ModuleResolver mr = new DefaultModuleResolver(moduleFolder, moduleRS);
        env.loadModule(mr, moduleName);	
        env.run(null);

        outModelRes.save(Collections.emptyMap());

        System.out.println("[ATL] Migration completed");
        System.out.println("[ATL] Output saved: " + outputXmiPath);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 8) {
            System.err.println("Usage:");
            System.err.println("java AtlMigratorRunner <moduleName> <moduleFolder> <sourceEcore> <targetEcore> <sourceXmi> <outputXmi> <sourceAlias> <targetAlias>");
            System.exit(1);
        }

        runAtl(
                args[0],
                args[1],
                args[2],
                args[3],
                args[4],
                args[5],
                args[6],
                args[7]
        );
    }
}

