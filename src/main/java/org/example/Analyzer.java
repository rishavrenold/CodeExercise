package org.example;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.*;

/**
 * Main program to analyze organization CSV and print:
 * - managers earning less than required (by how much)
 * - managers earning more than allowed (by how much)
 * - employees with reporting line longer than 4 (and by how many)
 *
 * Usage:
 *   java -jar org-analyzer.jar path/to/employees.csv
 */
public class Analyzer {

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("Usage: java -jar org-analyzer.jar path/to/employees.csv");
            System.exit(2);
        }
        File csv = new File(args[0]);
        if (!csv.exists() || !csv.isFile()) {
            System.err.println("File does not exist: " + args[0]);
            System.exit(2);
        }
        List<Employee> employees = readCsv(csv);
        AnalysisResult result = analyze(employees);

        result.printToConsole();
    }

    /**
     * Reads CSV. Assumes header exists. Simple split on commas (no special quoting).
     */
    public static List<Employee> readCsv(File file) throws IOException {
        List<Employee> list = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line = br.readLine();
            if (line == null) return list;
            // assume header - skip
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                String[] cols = line.split(",", -1);
                if (cols.length < 5) {
                    System.err.println("Skipping malformed line: " + line);
                    continue;
                }
                String id = cols[0].trim();
                String first = cols[1].trim();
                String last = cols[2].trim();
                double salary;
                try {
                    salary = Double.parseDouble(cols[3].trim());
                } catch (NumberFormatException nfe) {
                    System.err.println("Skipping line with invalid salary: " + line);
                    continue;
                }
                String managerId = cols[4].trim();
                Employee e = new Employee(id, first, last, salary, managerId);
                list.add(e);
            }
        }
        return list;
    }

    /**
     * Build relationships and perform the three analyses.
     */
    public static AnalysisResult analyze(List<Employee> employees) {
        Map<String, Employee> byId = new HashMap<>();
        for (Employee e : employees) byId.put(e.getId(), e);

        // link manager and direct reports
        for (Employee e : employees) {
            String mId = e.getManagerId();
            if (mId != null && !mId.isEmpty()) {
                Employee m = byId.get(mId);
                if (m != null) {
                    e.setManager(m);
                    m.getDirectReports().add(e);
                } else {
                    System.err.println("Warning: manager id " + mId + " not found for employee " + e.getId());
                    // leave manager null
                }
            }
        }

        AnalysisResult result = new AnalysisResult();

        // check manager salaries
        for (Employee m : employees) {
            List<Employee> dr = m.getDirectReports();
            if (dr.isEmpty()) continue; // not a manager
            double sum = 0;
            for (Employee e : dr) sum += e.getSalary();
            double avg = sum / dr.size();

            double lower = avg * 1.2; // at least 20% more than avg
            double upper = avg * 1.5; // no more than 50% more than avg

            if (m.getSalary() < lower - 1e-9) {
                double diff = lower - m.getSalary();
                result.underPaid.put(m, diff);
            } else if (m.getSalary() > upper + 1e-9) {
                double diff = m.getSalary() - upper;
                result.overPaid.put(m, diff);
            }
        }

        // compute depths to CEO(s) - count of managers between employee and a root (managerless)
        // Use memoization and cycle detection.
        Map<Employee, Integer> depthMemo = new HashMap<>();
        Set<Employee> visiting = new HashSet<>();
        for (Employee e : employees) {
            int depth = computeDepth(e, depthMemo, visiting);
            if (depth < 0) {
                result.cyclicEmployees.add(e);
            } else if (depth > 4) {
                result.tooLongReporting.put(e, depth - 4);
            }
        }

        return result;
    }

    /**
     * Returns number of managers between the employee and a root (CEO).
     * If e has no manager -> depth 0.
     * If cycle detected -> returns -1.
     */
    private static int computeDepth(Employee e, Map<Employee, Integer> memo, Set<Employee> visiting) {
        if (memo.containsKey(e)) return memo.get(e);
        if (visiting.contains(e)) {
            // cycle
            memo.put(e, -1);
            return -1;
        }
        visiting.add(e);
        Employee m = e.getManager();
        int depth;
        if (m == null) {
            depth = 0;
        } else {
            int md = computeDepth(m, memo, visiting);
            if (md < 0) {
                depth = -1;
            } else {
                depth = md + 1;
            }
        }
        visiting.remove(e);
        memo.put(e, depth);
        return depth;
    }

    /**
     * Simple container for results with pretty printing.
     */
    public static class AnalysisResult {
        public final Map<Employee, Double> underPaid = new LinkedHashMap<>();
        public final Map<Employee, Double> overPaid = new LinkedHashMap<>();
        public final Map<Employee, Integer> tooLongReporting = new LinkedHashMap<>();
        public final List<Employee> cyclicEmployees = new ArrayList<>();

        public void printToConsole() {
            System.out.println("=== Manager salary checks ===");
            if (underPaid.isEmpty() && overPaid.isEmpty()) {
                System.out.println("All managers are within the required 20%-50% range above the average of their direct reports.");
            } else {
                if (!underPaid.isEmpty()) {
                    System.out.println("\nManagers earning LESS than required (need additional amount):");
                    for (Map.Entry<Employee, Double> e : underPaid.entrySet()) {
                        System.out.printf("%s: under by %.2f%n", e.getKey(), e.getValue());
                    }
                }
                if (!overPaid.isEmpty()) {
                    System.out.println("\nManagers earning MORE than allowed (excess amount):");
                    for (Map.Entry<Employee, Double> e : overPaid.entrySet()) {
                        System.out.printf("%s: over by %.2f%n", e.getKey(), e.getValue());
                    }
                }
            }

            System.out.println("\n=== Reporting line length checks ===");
            if (tooLongReporting.isEmpty()) {
                System.out.println("No employees have reporting lines longer than 4 managers to the CEO.");
            } else {
                System.out.println("Employees with reporting lines longer than 4 (by how many):");
                for (Map.Entry<Employee, Integer> e : tooLongReporting.entrySet()) {
                    System.out.printf("%s: too long by %d (managers between employee and CEO).%n",
                            e.getKey(), e.getValue());
                }
            }

            if (!cyclicEmployees.isEmpty()) {
                System.out.println("\n=== Cycles detected ===");
                System.out.println("Cycle(s) detected in management chain involving:");
                for (Employee e : cyclicEmployees) {
                    System.out.println(" - " + e);
                }
                System.out.println("Please fix cycles in managerId assignments.");
            }
        }
    }
}
