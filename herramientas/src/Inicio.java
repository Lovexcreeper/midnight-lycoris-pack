import java.io.File;
import java.util.*;

/**
 * Arranque del pack: actualiza con packwiz y despues aplica los parches.
 * Va en el zip de la instancia y no se actualiza solo, por eso hace lo minimo:
 * la logica de parches vive en parches/lycoris-parches.jar, que si llega con el pack.
 */
public class Inicio {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("Uso: java -jar lycoris-inicio.jar <url de pack.toml>");
            System.exit(2);
        }
        String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
        int r = correr(java, "-jar", "packwiz-installer-bootstrap.jar", args[0]);
        if (r != 0) System.exit(r);
        System.exit(correr(java, "-jar", "parches" + File.separator + "lycoris-parches.jar"));
    }

    static int correr(String... orden) throws Exception {
        return new ProcessBuilder(orden).inheritIO().start().waitFor();
    }
}
