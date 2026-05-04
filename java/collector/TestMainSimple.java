package com.coevolution.collector.tests;

import com.coevolution.collector.git.GitRepositoryManager;
import java.io.IOException;

public class TestMainSimple {
    public static void main(String[] args) throws IOException {
        GitRepositoryManager mgr = new GitRepositoryManager();
        mgr.scanAllRepos("../../data");
        mgr.close();
        System.out.println("Ã¢Å“â€¦ TEST TERMINÃƒâ€° ! Total Ecore: " + mgr.getTotalEcoreFiles());
    }
}


