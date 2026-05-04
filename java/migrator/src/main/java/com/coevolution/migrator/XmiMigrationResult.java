package com.coevolution.migrator;

import java.util.ArrayList;
import java.util.List;

public class XmiMigrationResult {
    public int    total         = 0;
    public int    success       = 0;
    public int    failed        = 0;
    public long   avgDurationMs = 0;
    public String outputDir     = "";
    public final List<FileResult> fileResults = new ArrayList<>();

    public static class FileResult {
        public final String  inputFile;
        public final String  outputFile;
        public final boolean success;
        public final String  errorMessage;
        public final long    durationMs;
        public FileResult(String i, String o, boolean s, String e, long d) {
            inputFile=i; outputFile=o; success=s; errorMessage=e; durationMs=d;
        }
    }
}

