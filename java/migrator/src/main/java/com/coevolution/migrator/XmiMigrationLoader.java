package com.coevolution.migrator;

import com.coevolution.core.emf.MetamodelLoader;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EPackage;
import org.eclipse.emf.ecore.EcorePackage;
import org.eclipse.emf.ecore.resource.Resource;
import org.eclipse.emf.ecore.resource.ResourceSet;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class XmiMigrationLoader {

    public List<File> findXmiFiles(File xmiDirectory) {
        List<File> result = new ArrayList<>();
        if (xmiDirectory == null || !xmiDirectory.exists()) return result;
        File[] files = xmiDirectory.listFiles(f -> f.getName().endsWith(".xmi"));
        if (files != null) {
            for (File f : files) result.add(f);
        }
        return result;
    }

    public ResourceSet prepareResourceSet(File m1EcoreFile) throws Exception {

        EPackage.Registry.INSTANCE.put(
            EcorePackage.eNS_URI,
            EcorePackage.eINSTANCE
        );
        Resource.Factory.Registry.INSTANCE
            .getExtensionToFactoryMap()
            .put("ecore", new XMIResourceFactoryImpl());
        Resource.Factory.Registry.INSTANCE
            .getExtensionToFactoryMap()
            .put("xmi", new XMIResourceFactoryImpl());

        MetamodelLoader loader = new MetamodelLoader();
        loader.load(m1EcoreFile.getAbsolutePath());

        ResourceSet rs = new ResourceSetImpl();
        rs.getResourceFactoryRegistry()
          .getExtensionToFactoryMap()
          .put("xmi", new XMIResourceFactoryImpl());
        rs.getResourceFactoryRegistry()
          .getExtensionToFactoryMap()
          .put("ecore", new XMIResourceFactoryImpl());

        return rs;
    }

    public Resource loadXmi(File xmiFile, ResourceSet rs) throws Exception {
        URI uri = URI.createFileURI(xmiFile.getAbsolutePath());
        Resource resource = rs.getResource(uri, true);
        resource.load(null);
        return resource;
    }
}

