import java.nio.file.*;
import java.util.*;
import software.bernie.geckolib.core.molang.MolangParser;

/** Lee expresiones (una por linea) y dice cuales no entiende el parser de GeckoLib 4.4.9. */
public class Probe {
    public static void main(String[] a) throws Exception {
        int bad = 0;
        for (String line : Files.readAllLines(Paths.get(a[0]))) {
            if (line.isBlank()) continue;
            try {
                MolangParser.parseJson(new com.google.gson.JsonPrimitive(line));
                System.out.println("OK   " + line);
            } catch (Throwable t) {
                bad++;
                System.out.println("FAIL " + line + "   <- " + t);
            }
        }
        System.out.println("fallan: " + bad);
    }
}
