package com.coevolution.analyzer.diff.diff;

import com.coevolution.analyzer.diff.comparator.MetamodelComparator;
import com.coevolution.analyzer.diff.model.DiffDelta;
import org.eclipse.emf.ecore.*;
import java.util.*;

public class DiffCategorizer {

    private static final double RENAME_THRESHOLD = 0.50;
    private static final double LEV_MIN_THRESHOLD = 0.40;

    public List<DiffDelta> categorize(MetamodelComparator.Snapshot s1,
                                      MetamodelComparator.Snapshot s2) {
        List<DiffDelta> deltas = new ArrayList<>();

        for (String name : s2.classes.keySet())
            if (!s1.classes.containsKey(name))
                deltas.add(new DiffDelta(DiffDelta.Kind.ADD,
                        DiffDelta.ElementType.CLASS, name, "EClass added"));
        for (String name : s1.classes.keySet())
            if (!s2.classes.containsKey(name))
                deltas.add(new DiffDelta(DiffDelta.Kind.DELETE,
                        DiffDelta.ElementType.CLASS, name, "EClass removed"));

        List<String> rawAdded   = new ArrayList<>();
        List<String> rawDeleted = new ArrayList<>();
        for (String key : s2.features.keySet())
            if (!s1.features.containsKey(key)) rawAdded.add(key);
        for (String key : s1.features.keySet())
            if (!s2.features.containsKey(key)) rawDeleted.add(key);

        Set<String> matchedAdded   = new LinkedHashSet<>();
        Set<String> matchedDeleted = new LinkedHashSet<>();

        for (String addedKey : rawAdded) {
            EStructuralFeature addedF = s2.features.get(addedKey);
            if (!(addedF instanceof EAttribute)) continue;

            String addedClass = classOf(addedKey);
            String addedName  = nameOf(addedKey);
            String bestKey    = null;
            double bestScore  = 0.0;

            for (String deletedKey : rawDeleted) {
                if (matchedDeleted.contains(deletedKey)) continue;
                EStructuralFeature deletedF = s1.features.get(deletedKey);
                if (!(deletedF instanceof EAttribute)) continue;

                String deletedClass = classOf(deletedKey);
                String deletedName  = nameOf(deletedKey);

                if (!addedClass.equalsIgnoreCase(deletedClass)) continue;

                if (addedName.equalsIgnoreCase(deletedName)) continue;

                double score = combinedScore(deletedName, addedName,
                        (EAttribute) deletedF, (EAttribute) addedF);

                if (score >= RENAME_THRESHOLD && score > bestScore) {
                    bestScore = score;
                    bestKey   = deletedKey;
                }
            }

            if (bestKey != null) {
                String renameLabel = bestKey + " -> " + addedKey;
                deltas.add(new DiffDelta(DiffDelta.Kind.RENAME,
                        DiffDelta.ElementType.ATTRIBUTE, renameLabel,
                        "Attribute renamed (score=" + String.format("%.2f", bestScore) + ")"));
                matchedAdded.add(addedKey);
                matchedDeleted.add(bestKey);
                System.out.println("[DIFF] RENAME " + renameLabel
                        + " (score=" + String.format("%.2f", bestScore) + ")");
            }
        }

        for (String key : rawAdded) {
            if (matchedAdded.contains(key)) continue;
            EStructuralFeature f = s2.features.get(key);
            DiffDelta.ElementType t = f instanceof EReference
                    ? DiffDelta.ElementType.REFERENCE : DiffDelta.ElementType.ATTRIBUTE;
            deltas.add(new DiffDelta(DiffDelta.Kind.ADD, t, key, "Feature added"));
        }
        for (String key : rawDeleted) {
            if (matchedDeleted.contains(key)) continue;
            EStructuralFeature f = s1.features.get(key);
            DiffDelta.ElementType t = f instanceof EReference
                    ? DiffDelta.ElementType.REFERENCE : DiffDelta.ElementType.ATTRIBUTE;
            deltas.add(new DiffDelta(DiffDelta.Kind.DELETE, t, key, "Feature removed"));
        }

        return deltas;
    }


    private double combinedScore(String nameA, String nameB,
            EAttribute fa, EAttribute fb) {
        if (nameA == null || nameB == null) return 0.0;

        String a = nameA.toLowerCase(), b = nameB.toLowerCase();

        if (a.contains(b) || b.contains(a)) return 0.0;

        double levScore = similarity(nameA, nameB);

        if (levScore < LEV_MIN_THRESHOLD) return 0.0;

        double typeScore = 0.0;
        EClassifier tA = fa.getEType();
        EClassifier tB = fb.getEType();
        if (tA != null && tB != null && tA.getName() != null
                && tA.getName().equals(tB.getName())) {
            typeScore = 1.0;
        }

        return levScore * 0.60 + typeScore * 0.40;
    }

    private String classOf(String key) {
        if (key == null) return "";
        return key.contains("::") ? key.substring(0, key.lastIndexOf("::")).trim() : "";
    }

    private String nameOf(String key) {
        if (key == null) return "";
        return key.contains("::") ? key.substring(key.lastIndexOf("::") + 2).trim() : key.trim();
    }

    private double similarity(String a, String b) {
        if (a == null || b == null) return 0.0;
        a = a.toLowerCase(); b = b.toLowerCase();
        if (a.equals(b)) return 1.0;
        int maxLen = Math.max(a.length(), b.length());
        if (maxLen == 0) return 1.0;
        return 1.0 - (double) levenshtein(a, b) / maxLen;
    }

    private int levenshtein(String a, String b) {
        int[] dp = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) dp[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int prev = dp[0]; dp[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int temp = dp[j];
                dp[j] = a.charAt(i - 1) == b.charAt(j - 1)
                        ? prev
                        : 1 + Math.min(prev, Math.min(dp[j], dp[j - 1]));
                prev = temp;
            }
        }
        return dp[b.length()];
    }
}

