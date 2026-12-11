package com.soin.services.osb;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.logging.Logger;

public class ImportService {

    private static final Logger LOG = Logger.getLogger(ImportService.class.getName());

    /** Cantidad de líneas finales de la salida de configjar que se incluyen en el error. */
    private static final int TAIL_LINES = 20;

    /**
     * Ejecuta {@code $ORACLE_HOME/osb/tools/configjar/configjar.sh -settingsfile <configXmlPath>}
     * en un proceso aparte (ConfigJar en la misma JVM choca con Apache POI).
     */
    public static void importConfigJar(String configXmlPath) throws Exception {

        String oracleHome = System.getenv("ORACLE_HOME");
        if (oracleHome == null || oracleHome.trim().isEmpty()) {
            throw new IllegalStateException("Falta la variable de ambiente ORACLE_HOME");
        }

        String script = oracleHome + "/osb/tools/configjar/configjar.sh";
        if (!new File(script).isFile()) {
            throw new IllegalStateException("No existe el script de ConfigJar: " + script);
        }

        // Ruta absoluta: no depender de cómo el script resuelva el cwd.
        String settings = new File(configXmlPath).getAbsolutePath();

        // En Windows un .sh no se ejecuta directo: se invoca vía bash (Git Bash).
        ProcessBuilder pb = new ProcessBuilder("bash", script, "-settingsfile", settings);
        pb.redirectErrorStream(true);

        LOG.info("Ejecutando ConfigJar: " + script + " -settingsfile " + settings);

        Process process = pb.start();
        Deque<String> tail = new ArrayDeque<String>();

        try {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), Charset.defaultCharset()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    System.out.println(line); // salida en vivo de configjar
                    if (tail.size() == TAIL_LINES) {
                        tail.removeFirst();
                    }
                    tail.addLast(line);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                StringBuilder msg = new StringBuilder("ConfigJar terminó con código " + exitCode);
                if (!tail.isEmpty()) {
                    msg.append(". Últimas líneas:");
                    for (String l : tail) {
                        msg.append('\n').append(l);
                    }
                }
                throw new RuntimeException(msg.toString());
            }
        } catch (InterruptedException e) {
            process.destroy();
            Thread.currentThread().interrupt();
            throw e;
        }

        LOG.info("Import exitoso.");
    }
}
