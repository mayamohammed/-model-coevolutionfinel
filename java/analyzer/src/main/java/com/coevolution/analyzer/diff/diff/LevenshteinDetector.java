package com.coevolution.analyzer.diff.diff;

import com.coevolution.analyzer.diff.comparator.MetamodelComparator;
import com.coevolution.analyzer.diff.model.DiffDelta;
import java.util.*;

public class LevenshteinDetector {

    
    public List<DiffDelta> detectAttributeRenames(List<DiffDelta> deltas,
            MetamodelComparator.Snapshot s1,
            MetamodelComparator.Snapshot s2,
            double threshold) {

        long renameCount = deltas.stream()
                .filter(d -> d.getKind() == DiffDelta.Kind.RENAME)
                .count();
        System.out.println("[LEV] pass-through â€” " + renameCount
                + " RENAME(s) dÃ©jÃ  dÃ©tectÃ©s par DiffCategorizer");
        for (DiffDelta d : deltas)
            if (d.getKind() == DiffDelta.Kind.RENAME)
                System.out.println("[LEV]   RENAME: " + d.getElement());

        return new ArrayList<>(deltas);
    }
}

