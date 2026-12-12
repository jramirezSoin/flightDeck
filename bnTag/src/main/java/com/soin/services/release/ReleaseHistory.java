package com.soin.services.release;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Historial del release: <release>/control/historial.jsonl, un evento JSON por línea y solo se agrega
 * (nunca se reescribe), así bnTag (instalaciones) y FlightDeck (liberaciones) pueden escribir en el mismo
 * archivo sin pisarse. Aquí se registran las instalaciones de JARs; FlightDeck registra las liberaciones.
 * Un fallo al registrar solo se avisa: nunca debe romper la instalación.
 */
public class ReleaseHistory {

    // Revisión: ver recomendaciones R10 y R11 en bnTag/recomendaciones.txt.

    private static final Logger LOG = LogManager.getLogger(ReleaseHistory.class.getName());

    public static Path file(String releaseDir, String name) {
        return Paths.get(releaseDir, name, "control", "historial.jsonl");
    }

    /**
     * Registra que un JAR quedó instalado en el release.
     *
     * @param target  "OSB" o "SOA" (carpeta de JARs donde quedó)
     * @param project nombre del proyecto (puede ser null)
     * @param jar     archivo ya copiado al release (se calcula su tamaño y SHA-256)
     */
    public static void recordInstall(String releaseDir, String name, String target, String project, Path jar) {
        try {
            String line = "{"
                    + "\"at\":\"" + LocalDateTime.now().withNano(0) + "\","
                    + "\"type\":\"instalacion\","
                    + "\"user\":\"" + ReleaseInfo.escape(System.getProperty("user.name", "")) + "\","
                    + "\"target\":\"" + ReleaseInfo.escape(target) + "\","
                    + "\"project\":\"" + ReleaseInfo.escape(project == null ? "" : project) + "\","
                    + "\"jar\":\"" + ReleaseInfo.escape(jar.getFileName().toString()) + "\","
                    + "\"size\":" + Files.size(jar) + ","
                    + "\"sha256\":\"" + sha256(jar) + "\""
                    + "}\n";
            Path historyFile = file(releaseDir, name);
            Files.createDirectories(historyFile.getParent());
            Files.write(historyFile, line.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            LOG.info("Historial actualizado: " + historyFile);
        } catch (Exception e) {
            LOG.warn("No se pudo registrar la instalación en el historial: "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
