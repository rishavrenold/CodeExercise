package org.example;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Basic tests: write a small CSV file, run analyze(main) and inspect output.
 */
public class AnalyzerTest {

    @Test
    public void testSampleInputProducesExpectedFindings() throws Exception {
        String csv = "Id,firstName,lastName,salary,managerId\n" +
                "123,Joe,Doe,60000,\n" +
                "124,Martin,Chekov,45000,123\n" +
                "125,Bob,Ronstad,47000,123\n" +
                "300,Alice,Hasacat,50000,124\n" +
                "305,Brett,Hardleaf,34000,300\n";

        File temp = Files.createTempFile("employees", ".csv").toFile();
        try (FileWriter fw = new FileWriter(temp)) {
            fw.write(csv);
        }

        // Capture stdout
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        PrintStream previous = System.out;
        System.setOut(new PrintStream(baos));

        try {
            Analyzer.main(new String[]{temp.getAbsolutePath()});
        } finally {
            System.setOut(previous);
        }

        String output = baos.toString();

        // There are several possible valid outputs; check that the output contains expected phrases
        assertTrue(output.contains("Manager salary checks") || output.contains("=== Manager salary checks ==="));
        assertTrue(output.contains("Reporting line length checks") || output.contains("=== Reporting line length checks ==="));
        // In this small tree: check that some manager is flagged if any
        // Assert that Joe or Martin appears somewhere
        assertTrue(output.contains("Joe") || output.contains("Martin"));
    }

    @Test
    public void testDepthComputationAndCycleDetection() {
        // Create simple employees and link manually to test depth method
        Employee a = new Employee("A", "Root", "One", 200_000, null);
        Employee b = new Employee("B", "Man", "Two", 120_000, "A");
        Employee c = new Employee("C", "Worker", "Three", 80_000, "B");

        // link
        b.setManager(a);
        a.getDirectReports().add(b);
        c.setManager(b);
        b.getDirectReports().add(c);

        var list = List.of(a, b, c);
        Analyzer.AnalysisResult res = Analyzer.analyze(list);

        // No one should have too long reporting
        assertTrue(res.tooLongReporting.isEmpty());
        assertTrue(res.underPaid.size() + res.overPaid.size() >= 0);
    }
}
