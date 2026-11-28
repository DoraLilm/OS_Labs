package OS;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Random;

public class MatrixGenerator {
    public static void main(String[] args) throws IOException {
        if (args.length < 4) {
            System.err.println("Использование: MatrixGenerator <mode> <n> <m> <k>");
            return;
        }
        String mode = args[0];
        int n = Integer.parseInt(args[1]);
        int m = Integer.parseInt(args[2]);
        int k = Integer.parseInt(args[3]);
        Random random = new Random(42);

        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out));

        if (mode.equals("full")) {
            for (int i = 0; i < n * m; i++) out.writeInt(random.nextInt(10));
            for (int i = 0; i < m * k; i++) out.writeInt(random.nextInt(10));
        } else if (mode.equals("triangle")) {
            for (int i = 0; i < n; i++) {
                for (int j = 0; j <= i; j++) {
                    out.writeInt(random.nextInt(10));
                }
            }
            for (int i = 0; i < n * k; i++) out.writeInt(random.nextInt(10));
        } else {
            throw new IllegalArgumentException("Неизвестный режим генерации.");
        }
        out.flush();
    }
}