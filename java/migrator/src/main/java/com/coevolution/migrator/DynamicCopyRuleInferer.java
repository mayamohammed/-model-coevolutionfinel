package com.coevolution.migrator;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DynamicCopyRuleInferer {

    public static class CopyRule {
        public final String sourceClass;
        public final String sourceAttr;
        public final String targetClass;
        public final String targetAttr;

        public CopyRule(String sourceClass, String sourceAttr, String targetClass, String targetAttr) {
            this.sourceClass = sourceClass;
            this.sourceAttr = sourceAttr;
            this.targetClass = targetClass;
            this.targetAttr = targetAttr;
        }

        @Override
        public String toString() {
            return sourceClass + "::" + sourceAttr + " -> " + targetClass + "::" + targetAttr;
        }
    }

    public List<CopyRule> infer(List<String> actions, EcoreModelIndex v1, EcoreModelIndex v2) {
        List<CopyRule> rules = new ArrayList<>();
        Set<String> mapped = new LinkedHashSet<>();

        Pattern rename1 = Pattern.compile(
                "RENAME\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)\\s*->\\s*(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);

        Pattern rename2 = Pattern.compile(
                "RENAME\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)\\s*->\\s*(\\w+)",
                Pattern.CASE_INSENSITIVE);

        Pattern deleteP = Pattern.compile(
                "(?:DELETE|REMOVE)\\s+ATTRIBUTE\\s+(\\w+)::(\\w+)",
                Pattern.CASE_INSENSITIVE);

        for (String action : actions) {
            Matcher m1 = rename1.matcher(action);
            if (m1.find()) {
                CopyRule r = new CopyRule(
                        m1.group(1).trim(),
                        m1.group(2).trim(),
                        m1.group(3).trim(),
                        m1.group(4).trim()
                );
                rules.add(r);
                mapped.add(r.sourceClass + "::" + r.sourceAttr);
                continue;
            }

            Matcher m2 = rename2.matcher(action);
            if (m2.find()) {
                String cls = m2.group(1).trim();
                String srcAttr = m2.group(2).trim();
                String dstAttr = m2.group(3).trim();

                String targetClass = v2.findDeclaringClassOfAttribute(cls, dstAttr);
                if (targetClass == null) targetClass = cls;

                CopyRule r = new CopyRule(cls, srcAttr, targetClass, dstAttr);
                rules.add(r);
                mapped.add(r.sourceClass + "::" + r.sourceAttr);
            }
        }

        for (String action : actions) {
            Matcher m = deleteP.matcher(action);
            if (!m.find()) continue;

            String srcClass = m.group(1).trim();
            String srcAttr = m.group(2).trim();
            String key = srcClass + "::" + srcAttr;

            if (mapped.contains(key)) continue;

            List<String> candidates = v2.getAllAttributeNames(srcClass);
            String best = bestMatch(srcAttr, candidates);

            if (best != null) {
                String targetClass = v2.findDeclaringClassOfAttribute(srcClass, best);
                if (targetClass == null) targetClass = srcClass;

                CopyRule r = new CopyRule(srcClass, srcAttr, targetClass, best);
                rules.add(r);
                mapped.add(key);
            }
        }

        return rules;
    }

    private String bestMatch(String src, List<String> candidates) {
        if (candidates == null || candidates.isEmpty()) return null;

        String best = null;
        int bestScore = Integer.MAX_VALUE;
        String nsrc = normalize(src);

        for (String c : candidates) {
            String nc = normalize(c);
            int score = levenshtein(nsrc, nc);

            if (nsrc.equals(nc)) score -= 10;
            if (nsrc.length() >= 3 && nc.contains(nsrc)) score -= 3;
            if (nc.length() >= 3 && nsrc.contains(nc)) score -= 3;

            if (score < bestScore) {
                bestScore = score;
                best = c;
            }
        }

        if (best == null) return null;

        double normalizedDistance = (double) bestScore / Math.max(nsrc.length(), 1);
        return (bestScore <= 1 || normalizedDistance <= 0.34) ? best : null;
    }

    private String normalize(String s) {
        return s == null ? "" : s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private int levenshtein(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];

        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;

        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(
                        Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                );
            }
        }

        return dp[a.length()][b.length()];
    }
}

