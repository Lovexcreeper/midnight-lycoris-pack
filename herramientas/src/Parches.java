import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/**
 * Aplica (y crea) parches de jars sin redistribuir el mod original.
 * Un .parche es un zip: parche.properties, borrar.txt y delta/<entrada>.
 * Cada delta reconstruye una entrada copiando trozos del original e insertando lo nuevo.
 *
 *   sin argumentos                                  aplica parches/*.parche sobre parches/base, salida en mods/
 *   crear <original.jar> <parchado.jar> <x.parche>  crea un parche
 */
public class Parches {
    static final Path DIR = Paths.get("parches"), BASE = DIR.resolve("base"), MODS = Paths.get("mods");
    static final Path ESTADO = DIR.resolve(".aplicados.properties");
    static final int MIN = 12;

    public static void main(String[] a) throws Exception {
        if (a.length == 4 && a[0].equals("crear")) crear(Paths.get(a[1]), Paths.get(a[2]), Paths.get(a[3]));
        else if (a.length == 0) aplicarTodos();
        else { System.err.println("Uso: [crear original.jar parchado.jar salida.parche]"); System.exit(2); }
    }

    static void aplicarTodos() throws Exception {
        Properties antes = new Properties(), ahora = new Properties();
        if (Files.exists(ESTADO)) try (InputStream in = Files.newInputStream(ESTADO)) { antes.load(in); }
        List<Path> lista = new ArrayList<>();
        try (DirectoryStream<Path> d = Files.newDirectoryStream(DIR, "*.parche")) { for (Path p : d) lista.add(p); }
        Collections.sort(lista);
        Files.createDirectories(MODS);
        for (Path p : lista) {
            Map<String, byte[]> z = leer(p);
            Properties m = new Properties();
            m.load(new ByteArrayInputStream(z.get("parche.properties")));
            String salida = nombreSeguro(m.getProperty("salida")), base = nombreSeguro(m.getProperty("base"));
            String huella = sha(Files.readAllBytes(p));
            Path destino = MODS.resolve(salida);
            if (Files.exists(destino) && (huella + ":" + sha(Files.readAllBytes(destino))).equals(antes.getProperty(salida))) {
                ahora.setProperty(salida, antes.getProperty(salida));
                continue;
            }
            Path original = BASE.resolve(base);
            if (!Files.exists(original)) throw new IOException("Falta el mod original: " + original);
            byte[] bytesBase = Files.readAllBytes(original);
            if (!sha(bytesBase).equals(m.getProperty("baseSha256")))
                throw new IOException("El original no es la version esperada: " + original);
            byte[] listo = parchar(leer(original), z);
            Path tmp = DIR.resolve(salida + ".tmp");
            Files.write(tmp, listo);
            Files.move(tmp, destino, StandardCopyOption.REPLACE_EXISTING);
            ahora.setProperty(salida, huella + ":" + sha(listo));
            System.out.println("Parchado: " + salida);
        }
        // Lo que creamos antes y ya no tiene parche se retira.
        for (String viejo : antes.stringPropertyNames())
            if (!ahora.containsKey(viejo)) Files.deleteIfExists(MODS.resolve(nombreSeguro(viejo)));
        try (OutputStream o = Files.newOutputStream(ESTADO)) { ahora.store(o, null); }
        System.out.println("Parches al dia: " + lista.size());
    }

    static byte[] parchar(Map<String, byte[]> orig, Map<String, byte[]> z) throws Exception {
        for (String n : new String(z.get("borrar.txt"), StandardCharsets.UTF_8).split("\n")) if (!n.isEmpty()) orig.remove(n);
        for (Map.Entry<String, byte[]> e : z.entrySet())
            if (e.getKey().startsWith("delta/")) {
                String n = e.getKey().substring(6);
                orig.put(n, desdelta(orig.getOrDefault(n, new byte[0]), e.getValue()));
            }
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream o = new ZipOutputStream(b)) {
            // El manifiesto va primero, como espera JarInputStream.
            byte[] mf = orig.remove("META-INF/MANIFEST.MF");
            if (mf != null) poner(o, "META-INF/MANIFEST.MF", mf);
            for (Map.Entry<String, byte[]> e : orig.entrySet()) poner(o, e.getKey(), e.getValue());
        }
        return b.toByteArray();
    }

    static void crear(Path orig, Path nuevo, Path salida) throws Exception {
        Map<String, byte[]> a = leer(orig), b = leer(nuevo);
        Map<String, byte[]> z = new LinkedHashMap<>();
        StringBuilder props = new StringBuilder(), borrar = new StringBuilder();
        props.append("base=").append(esc(orig.getFileName().toString())).append('\n');
        props.append("baseSha256=").append(sha(Files.readAllBytes(orig))).append('\n');
        props.append("salida=").append(esc(nuevo.getFileName().toString())).append('\n');
        for (String n : a.keySet()) if (!b.containsKey(n)) borrar.append(n).append('\n');
        z.put("parche.properties", props.toString().getBytes(StandardCharsets.UTF_8));
        z.put("borrar.txt", borrar.toString().getBytes(StandardCharsets.UTF_8));
        for (Map.Entry<String, byte[]> e : b.entrySet())
            if (!Arrays.equals(a.get(e.getKey()), e.getValue()))
                z.put("delta/" + e.getKey(), delta(a.getOrDefault(e.getKey(), new byte[0]), e.getValue()));
        try (ZipOutputStream o = new ZipOutputStream(Files.newOutputStream(salida))) {
            for (Map.Entry<String, byte[]> e : z.entrySet()) poner(o, e.getKey(), e.getValue());
        }
        // Comprobacion: reconstruir y comparar entrada por entrada.
        Map<String, byte[]> r = leerBytes(parchar(leer(orig), leer(salida)));
        if (!r.keySet().equals(b.keySet())) throw new IOException("Las entradas no coinciden");
        for (String n : b.keySet()) if (!Arrays.equals(r.get(n), b.get(n))) throw new IOException("No coincide " + n);
        System.out.println("OK " + salida.getFileName() + " (" + Files.size(salida) + " bytes)");
    }

    static byte[] delta(byte[] o, byte[] n) throws Exception {
        Map<String, List<Integer>> idx = new HashMap<>();
        for (int i = 0; i + MIN <= o.length; i++)
            idx.computeIfAbsent(new String(o, i, MIN, StandardCharsets.ISO_8859_1), k -> new ArrayList<>()).add(i);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(b);
        d.writeUTF(sha(n));
        int i = 0, lit = 0;
        while (i < n.length) {
            int mejor = 0, pos = 0;
            if (i + MIN <= n.length)
                for (int c : idx.getOrDefault(new String(n, i, MIN, StandardCharsets.ISO_8859_1), Collections.emptyList())) {
                    int l = 0;
                    while (c + l < o.length && i + l < n.length && o[c + l] == n[i + l]) l++;
                    if (l > mejor) { mejor = l; pos = c; }
                }
            if (mejor >= MIN) {
                if (i > lit) { d.writeByte(1); d.writeInt(i - lit); d.write(n, lit, i - lit); }
                d.writeByte(0); d.writeInt(pos); d.writeInt(mejor);
                i += mejor; lit = i;
            } else i++;
        }
        if (i > lit) { d.writeByte(1); d.writeInt(i - lit); d.write(n, lit, i - lit); }
        d.writeByte(2);
        return b.toByteArray();
    }

    static byte[] desdelta(byte[] o, byte[] delta) throws Exception {
        DataInputStream d = new DataInputStream(new ByteArrayInputStream(delta));
        String esperado = d.readUTF();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int op; (op = d.readByte()) != 2; ) {
            if (op == 0) { int p = d.readInt(); b.write(o, p, d.readInt()); }
            else { byte[] t = new byte[d.readInt()]; d.readFully(t); b.write(t, 0, t.length); }
        }
        if (!sha(b.toByteArray()).equals(esperado)) throw new IOException("Parche danado o de otra version");
        return b.toByteArray();
    }

    static Map<String, byte[]> leer(Path p) throws IOException { return leerBytes(Files.readAllBytes(p)); }

    static Map<String, byte[]> leerBytes(byte[] zip) throws IOException {
        Map<String, byte[]> r = new LinkedHashMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                byte[] t = new byte[65536];
                for (int l; (l = z.read(t)) > 0; ) b.write(t, 0, l);
                r.put(e.getName(), b.toByteArray());
            }
        }
        if (r.isEmpty()) throw new IOException("Zip vacio o danado");
        return r;
    }

    static void poner(ZipOutputStream o, String n, byte[] b) throws IOException {
        ZipEntry e = new ZipEntry(n);
        e.setTime(315619200000L);
        o.putNextEntry(e); o.write(b); o.closeEntry();
    }

    static String nombreSeguro(String n) throws IOException {
        if (n == null || n.contains("/") || n.contains("\\") || n.startsWith(".")) throw new IOException("Nombre no valido: " + n);
        return n;
    }

    static String esc(String s) { return s.replace("\\", "\\\\"); }

    static String sha(byte[] b) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(b)) s.append(String.format("%02x", x));
        return s.toString();
    }
}
