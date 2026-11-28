package OS;

import java.io.*;
import java.util.Random;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class MatrixLab {
    private static final long MOD = 1_000_000_007L;

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            printUsage();
            return;
        }

        switch (args[0].toLowerCase()) {
            case "multiply":
                if (args.length != 5) { printUsage(); return; }
                multiply(args);
                break;
            case "triangle":
                if (args.length != 5) { printUsage(); return; }
                triangle(args);
                break;
            case "power":
                if (args.length != 4) { printUsage(); return; }
                power(args);
                break;
            default:
                printUsage();
        }
    }

    private static void printUsage() {
        System.out.println("Команды:");
        System.out.println("java OS.MatrixLab multiply n m k T");
        System.out.println("java OS.MatrixLab triangle n k T static|dynamic");
        System.out.println("java OS.MatrixLab power n p T");
    }

    private static void multiply(String[] args) throws Exception {
        int n = Integer.parseInt(args[1]);
        int m = Integer.parseInt(args[2]);
        int k = Integer.parseInt(args[3]);
        int threads = Integer.parseInt(args[4]);
        checkPositive(n, "n"); checkPositive(m, "m"); checkPositive(k, "k"); checkPositive(threads, "T");

        long transferStart = System.nanoTime();
        Process generator = startGenerator("full", n, m, k);
        int[][] a = new int[n][m];
        int[][] b = new int[m][k];

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(generator.getInputStream()))) {
            for (int i = 0; i < n; i++)
                for (int j = 0; j < m; j++) a[i][j] = in.readInt();
            for (int i = 0; i < m; i++)
                for (int j = 0; j < k; j++) b[i][j] = in.readInt();
        }
        if (generator.waitFor() != 0) throw new IOException("Ошибка генерации матриц.");
        double transferTime = secondsSince(transferStart);

        long[][] c = new long[n][k];
        AtomicInteger completed = new AtomicInteger();
        AtomicBoolean finished = new AtomicBoolean(false);
        Thread progress = startProgress(completed, n, finished);

        // Прогрев JIT-компилятора (не входит в замер)
        if (n > 100) {
            int ws = Math.min(100, Math.min(n, Math.min(m, k)));
            long[][] wc = new long[ws][ws]; int[][] wa = new int[ws][ws]; int[][] wb = new int[ws][ws];
            for (int i = 0; i < ws; i++)
                for (int t = 0; t < ws; t++) {
                    long aval = wa[i][t];
                    for (int j = 0; j < ws; j++) wc[i][j] += aval * wb[t][j];
                }
        }

        Thread[] workers = new Thread[threads];
        long start = System.nanoTime();

        for (int id = 0; id < threads; id++) {
            final int from = id * n / threads;
            final int to = (id + 1) * n / threads;
            workers[id] = new Thread(() -> {
                for (int i = from; i < to; i++) {
                    // Оптимизированный порядок циклов i -> t -> j для кэш-локальности
                    for (int t = 0; t < m; t++) {
                        lo ng a_val = a[i][t];
                        for (int j = 0; j < k; j++) {
                            c[i][j] += a_val * b[t][j];
                        }
                    }
                    completed.incrementAndGet();
                }
            });
            workers[id].start();
        }

        joinAll(workers);
        double multiplyTime = secondsSince(start);
        finished.set(true);
        progress.join();

        long checksum = 0;
        for (long[] row : c) for (long value : row) checksum += value;

        System.out.printf("%nПередача данных: %.3f с%n", transferTime);
        System.out.printf("Умножение: %.3f с%n", multiplyTime);


System.out.println("Контрольная сумма: " + checksum);
    }

    private static void triangle(String[] args) throws Exception {
        int n = Integer.parseInt(args[1]);
        int k = Integer.parseInt(args[2]);
        int threads = Integer.parseInt(args[3]);
        String mode = args[4].toLowerCase();
        checkPositive(n, "n"); checkPositive(k, "k"); checkPositive(threads, "T");
        if (!mode.equals("static") && !mode.equals("dynamic"))
            throw new IllegalArgumentException("Режим должен быть static или dynamic.");

        long transferStart = System.nanoTime();
        Process generator = startGenerator("triangle", n, n, k);
        int[][] a = new int[n][];
        int[][] b = new int[n][k];

        try (DataInputStream in = new DataInputStream(new BufferedInputStream(generator.getInputStream()))) {
            for (int i = 0; i < n; i++) {
                a[i] = new int[i + 1];
                for (int j = 0; j <= i; j++) a[i][j] = in.readInt();
            }
            for (int i = 0; i < n; i++)
                for (int j = 0; j < k; j++) b[i][j] = in.readInt();
        }
        if (generator.waitFor() != 0) throw new IOException("Ошибка генерации матриц.");
        double transferTime = secondsSince(transferStart);

        long[][] c = new long[n][k];
        AtomicInteger completed = new AtomicInteger();
        AtomicInteger nextRow = new AtomicInteger();
        AtomicBoolean finished = new AtomicBoolean(false);

        Thread progress = startProgress(completed, n, finished);
        Thread[] workers = new Thread[threads];
        long start = System.nanoTime();

        for (int id = 0; id < threads; id++) {
            final int from = id * n / threads;
            final int to = (id + 1) * n / threads;
            workers[id] = new Thread(() -> {
                if (mode.equals("static")) {
                    for (int i = from; i < to; i++) {
                        calculateTriangleRow(i, a, b, c, k);
                        completed.incrementAndGet();
                    }
                } else {
                    while (true) {
                        int i = nextRow.getAndIncrement();
                        if (i >= n) break;
                        calculateTriangleRow(i, a, b, c, k);
                        completed.incrementAndGet();
                    }
                }
            });
            workers[id].start();
        }

        joinAll(workers);
        double multiplyTime = secondsSince(start);
        finished.set(true);
        progress.join();

        long checksum = 0;
        for (long[] row : c) for (long value : row) checksum += value;

        System.out.println("\nРаспределение: " + mode);
        System.out.printf("Передача данных: %.3f с%n", transferTime);
        System.out.printf("Умножение: %.3f с%n", multiplyTime);
        System.out.println("Контрольная сумма: " + checksum);
    }

    private static void calculateTriangleRow(int i, int[][] a, int[][] b, long[][] c, int k) {
        // Оптимизированный порядок циклов
        for (int t = 0; t <= i; t++) {
            long a_val = a[i][t];
            for (int j = 0; j < k; j++) {
                c[i][j] += a_val * b[t][j];
            }
        }
    }

private static void power(String[] args) throws Exception {
    int n = Integer.parseInt(args[1]);
    int p = Integer.parseInt(args[2]);
    int threads = Integer.parseInt(args[3]);

    checkPositive(n, "n"); checkPositive(p, "p"); checkPositive(threads, "T");

    // seed 42 для воспроизводимости тестов
    Random random = new Random(42);
    long[][] a = new long[n][n];
    for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
            a[i][j] = random.nextInt(10); 
        }
    }

    if (p == 1) {
        System.out.println("Время: 0.000 с");
        System.out.println("Контрольная сумма: " + checksumMod(a));
        return;
    }

    // Создаём НЕИЗМЕНЯЕМУЮ копию исходной матрицы для умножения
    long[][] base = new long[n][n];
    for (int i = 0; i < n; i++) {
        base[i] = a[i].clone(); // Глубокое копирование строки
    }

    // buffers[0] - текущий результат (только чтение), buffers[1] - следующий (только запись)
    long[][][] buffers = {a, new long[n][n]};
    AtomicInteger completed = new AtomicInteger();
    AtomicBoolean finished = new AtomicBoolean(false);
    int totalRows = (p - 1) * n;

    Thread progress = startProgress(completed, totalRows, finished);

    CyclicBarrier barrier = new CyclicBarrier(threads, () -> {
        long[][] temp = buffers[0];
        buffers[0] = buffers[1];
        buffers[1] = temp;
    });

    Thread[] workers = new Thread[threads];
    long start = System.nanoTime();

    for (int id = 0; id < threads; id++) {
        final int from = id * n / threads;
        final int to = (id + 1) * n / threads;

        workers[id] = new Thread(() -> {
            try {
                for (int step = 1; step < p; step++) {
                    for (int i = from; i < to; i++) {
                        // Обнуляем строку перед вычислением, так как буфер переиспользуется
                        for (int j = 0; j < n; j++) {
                            buffers[1][i][j] = 0;
                        }
                        
                        // умножаем buffers[0] (текущий результат) на base (исходная неизменяемая матрица)
                        for (int t = 0; t < n; t++) {
                            long a_val = buffers[0][i][t];
                            for (int j = 0; j < n; j++) {
                                buffers[1][i][j] = (buffers[1][i][j] + a_val * base[t][j]) % MOD;
                            }
                        }
                        completed.incrementAndGet();
                    }
                    barrier.await();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (BrokenBarrierException e) {
                throw new RuntimeException(e);
            }
        });
        workers[id].start();
    }

    joinAll(workers);
    double elapsed = secondsSince(start);
    finished.set(true);
    progress.join();

    System.out.printf("%nВремя возведения в степень: %.3f с%n", elapsed);
    System.out.println("Контрольная сумма по модулю " + MOD + ": " + checksumMod(buffers[0]));
}

    private static long checksumMod(long[][] matrix) {
        long sum = 0;
        for (long[] row : matrix)
            for (long value : row) sum = (sum + value) % MOD;
        return sum;
    }

    private static Process startGenerator(String mode, int n, int m, int k) throws IOException {
        String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + (isWindows() ? "java.exe" : "java");
        // ВАЖНО: добавлен префикс OS. перед именем класса
        return new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                "OS.MatrixGenerator", mode, String.valueOf(n), String.valueOf(m), String.valueOf(k))
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    private static Thread startProgress(AtomicInteger completed, int total, AtomicBoolean finished) {
        Thread thread = new Thread(() -> {
            int lastPercent = -1;
            while (!finished.get()) {
                int percent = completed.get() * 100 / total;
                if (percent != lastPercent) {
                    System.out.println("Прогресс: " + percent + "%");
                    lastPercent = percent;
                }
                try { Thread.sleep(200); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); break;
                }
            }
            if (lastPercent != 100) System.out.println("Прогресс: 100%");
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void joinAll(Thread[] threads) throws InterruptedException {
        for (Thread thread : threads) thread.join();
    }

    private static double secondsSince(long start) {
        return (System.nanoTime() - start) / 1_000_000_000.0;
    }

    private static void checkPositive(int value, String name) {
        if (value < 1) throw new


IllegalArgumentException(name + " должен быть не меньше 1.");
    }
}