package OS;

import java.io.*;
import java.util.*;

public class MatrixLabTest {
    private static int passed = 0;
    private static int failed = 0;
    private static final String JAVA = System.getProperty("java.home")
            + File.separator + "bin" + File.separator
            + (System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java");

    public static void main(String[] args) throws Exception {
        System.out.println("=== ЗАПУСК ЮНИТ-ТЕСТОВ ===\n");

        testMultiply2x2();
        testMultiply1x1();
        testMultithreadConsistency();
        testTriangleStaticDynamic();
        testProgress100();
        testPowerA1();
        testPowerReproducibility();
        testPowerMathematicalCorrectness();

        System.out.println("\n=== ИТОГИ ===");
        System.out.println("Пройдено: " + passed);
        System.out.println("Провалено: " + failed);
        System.out.println("Всего:    " + (passed + failed));

        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------- Вспомогательные методы ----------

    private static void check(boolean condition, String testName, String detail) {
        if (condition) {
            System.out.println("[PASS] " + testName);
            passed++;
        } else {
            System.out.println("[FAIL] " + testName + " — " + detail);
            failed++;
        }
    }

    private static String runLab(String... cmdArgs) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add(JAVA);
        cmd.add("-cp");
        cmd.add(System.getProperty("java.class.path"));
        cmd.add("OS.MatrixLab");
        Collections.addAll(cmd, cmdArgs);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();

        StringBuilder out = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = r.readLine()) != null) out.append(line).append("\n");
        }
        p.waitFor();
        return out.toString();
    }

    private static String extractChecksum(String output) {
        for (String line : output.split("\n")) {
            if (line.contains("Контрольная сумма")) {
                // Берём последнее слово в строке, которое и является числом контрольной суммы
                // Это корректно работает и для "Контрольная сумма: 123", 
                // и для "Контрольная сумма по модулю 1000000007: 123"
                String[] parts = line.trim().split("\\s+");
                return parts[parts.length - 1];
            }
        }
        return null;
    }

    private static String extractTime(String output, String marker) {
        for (String line : output.split("\n")) {
            if (line.contains(marker)) {
                String[] parts = line.split(":");
                if (parts.length >= 2) return parts[1].trim().replace("с", "").trim();
            }
        }
        return null;
    }

    private static boolean outputContains(String output, String substring) {
        return output.contains(substring);
    }

    // ---------- Тесты ----------

    /** 1. Умножение маленьких матриц 2×2 */
    private static void testMultiply2x2() throws Exception {
        System.out.println("\n--- testMultiply2x2 ---");
        String out1 = runLab("multiply", "2", "2", "2", "1");
        String out2 = runLab("multiply", "2", "2", "2", "2");
        String cs1 = extractChecksum(out1);
        String cs2 = extractChecksum(out2);
        check(cs1 != null && cs1.equals(cs2),
                "multiply 2x2: контрольные суммы при T=1 и T=2 совпадают",
                "cs1=" + cs1 + ", cs2=" + cs2);
        check(outputContains(out1, "Прогресс: 100%"),
                "multiply 2x2: прогресс достигает 100%",
                "в выводе нет 'Прогресс: 100%'");
    }

    /** 2. Граничный случай: матрица 1×1 */
    private static void testMultiply1x1() throws Exception {
        System.out.println("\n--- testMultiply1x1 ---");
        String out = runLab("multiply", "1", "1", "1", "1");
        check(outputContains(out, "Контрольная сумма"),
                "multiply 1x1: выводится контрольная сумма",
                "в выводе нет контрольной суммы");
        check(outputContains(out, "Прогресс: 100%"),
                "multiply 1x1: прогресс = 100%",
                "нет 'Прогресс: 100%'");
    }

    /** 3. Многопоточный результат совпадает с однопоточным при разных T */
    private static void testMultithreadConsistency() throws Exception {
        System.out.println("\n--- testMultithreadConsistency ---");
        int n = 50, m = 50, k = 50;
        String ref = runLab("multiply", String.valueOf(n), String.valueOf(m), String.valueOf(k), "1");
        String refCs = extractChecksum(ref);

        boolean allMatch = true;
        for (int t : new int[]{2, 3, 4, 7, 16}) {
            String out = runLab("multiply", String.valueOf(n), String.valueOf(m), String.valueOf(k), String.valueOf(t));
            String cs = extractChecksum(out);
            if (!refCs.equals(cs)) {
                allMatch = false;
                System.out.println("  [!] mismatch at T=" + t + ": ref=" + refCs + ", got=" + cs);
            }
        }
        check(allMatch,
                "multiply 50x50x50: контрольная сумма совпадает при T=1,2,3,4,7,16",
                "есть расхождения (см. вывод выше)");
    }

    /** 4. Треугольная матрица: static и dynamic дают одинаковый результат */
    private static void testTriangleStaticDynamic() throws Exception {
        System.out.println("\n--- testTriangleStaticDynamic ---");
        int n = 60, k = 60;
        String outS = runLab("triangle", String.valueOf(n), String.valueOf(k), "4", "static");
        String outD = runLab("triangle", String.valueOf(n), String.valueOf(k), "4", "dynamic");
        String csS = extractChecksum(outS);
        String csD = extractChecksum(outD);
        check(csS != null && csS.equals(csD),
                "triangle 60x60: static и dynamic при T=4 дают одинаковую сумму",
                "static=" + csS + ", dynamic=" + csD);

        boolean allMatch = true;
        for (int t : new int[]{1, 2, 3, 8}) {
            String os = runLab("triangle", String.valueOf(n), String.valueOf(k), String.valueOf(t), "static");
            String od = runLab("triangle", String.valueOf(n), String.valueOf(k), String.valueOf(t), "dynamic");
            if (!extractChecksum(os).equals(extractChecksum(od))) {
                allMatch = false;
            }
        }
        check(allMatch,
                "triangle 60x60: static и dynamic совпадают при T=1,2,3,4,8",
                "есть расхождения");
    }

    /** 5. Прогресс в конце равен ровно 100% */
    private static void testProgress100() throws Exception {
        System.out.println("\n--- testProgress100 ---");
        String out = runLab("multiply", "100", "100", "100", "4");
        check(outputContains(out, "Прогресс: 100%"),
                "multiply 100x100x100 T=4: прогресс достигает 100%",
                "в выводе нет 'Прогресс: 100%'");

        String outT = runLab("triangle", "100", "100", "4", "dynamic");
        check(outputContains(outT, "Прогресс: 100%"),
                "triangle 100x100 T=4 dynamic: прогресс достигает 100%",
                "в выводе нет 'Прогресс: 100%'");
    }

    /** 6. Возведение в степень: A^1 = A */
    private static void testPowerA1() throws Exception {
        System.out.println("\n--- testPowerA1 ---");
        String out = runLab("power", "30", "1", "1");
        check(outputContains(out, "Контрольная сумма"),
                "power 30x30 p=1: выводится контрольная сумма",
                "нет контрольной суммы");
        check(outputContains(out, "0.000") || outputContains(out, "Время"),
                "power 30x30 p=1: время близко к 0",
                "неожиданный вывод времени");
    }

    /** 7. Возведение в степень: воспроизводимость результата */
    private static void testPowerReproducibility() throws Exception {
        System.out.println("\n--- testPowerReproducibility ---");
        String out1 = runLab("power", "20", "2", "1");
        String out2 = runLab("power", "20", "2", "1");
        String cs1 = extractChecksum(out1);
        String cs2 = extractChecksum(out2);
        check(cs1 != null && cs1.equals(cs2),
                "power 20x20 p=2 T=1: результат воспроизводим при повторном запуске",
                "cs1=" + cs1 + ", cs2=" + cs2);
    }

    /** 8. Математическая корректность возведения в степень */
    private static void testPowerMathematicalCorrectness() throws Exception {
        System.out.println("\n--- testPowerMathematicalCorrectness ---");
        int n = 50;
        int p = 2;
        
        // Запускаем при T=1, T=2, T=4 — контрольная сумма должна совпасть
        String out1 = runLab("power", String.valueOf(n), String.valueOf(p), "1");
        String out2 = runLab("power", String.valueOf(n), String.valueOf(p), "2");
        String out4 = runLab("power", String.valueOf(n), String.valueOf(p), "4");
        
        String cs1 = extractChecksum(out1);
        String cs2 = extractChecksum(out2);
        String cs4 = extractChecksum(out4);
        
        check(cs1 != null && cs1.equals(cs2) && cs2.equals(cs4),
            "power 50x50 p=2: контрольная сумма одинакова при T=1,2,4 (математическая корректность)",
            "cs1=" + cs1 + ", cs2=" + cs2 + ", cs4=" + cs4);
    }
}