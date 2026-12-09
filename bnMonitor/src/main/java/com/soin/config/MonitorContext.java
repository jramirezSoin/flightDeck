package com.soin.config;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;

import com.soin.logging.Logging;

/**
 * Contexto de una ejecución de bnMonitor: configuración de conexión (application.properties,
 * ver {@link #execute}).
 */
public class MonitorContext {

    private static final Logger LOG = Logger.getLogger(MonitorContext.class.getName());

    // Conexión (application.properties)
    private String host1;
    private String host2;
    private int port;
    private String scriptDir;
    private String knownHosts;
    private String username;
    private String privateKey;

    /** Hosts del clúster donde se ejecuta cada comando, en orden. */
    public List<String> getHosts() {
        return Arrays.asList(host1, host2);
    }

    public String getHost1() {
        return host1;
    }

    public void setHost1(String host1) {
        this.host1 = host1;
    }

    public String getHost2() {
        return host2;
    }

    public void setHost2(String host2) {
        this.host2 = host2;
    }

    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    /** Directorio remoto donde viven los scripts de monitoreo (siempre termina en "/"). */
    public String getScriptDir() {
        return scriptDir;
    }

    public void setScriptDir(String scriptDir) {
        if (!scriptDir.endsWith("/")) {
            scriptDir += "/";
        }
        this.scriptDir = scriptDir;
    }

    /** Ruta del known_hosts para verificar el servidor SSH; null = no se verifica. */
    public String getKnownHosts() {
        return knownHosts;
    }

    public void setKnownHosts(String knownHosts) {
        this.knownHosts = knownHosts;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPrivateKey() {
        return privateKey;
    }

    public void setPrivateKey(String privateKey) {
        this.privateKey = privateKey;
    }

    /** Devuelve el valor de una propiedad obligatoria o falla nombrándola. */
    private static String required(String key) {
        String value = Config.prop.getProperty(key);

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(
                "Falta la propiedad requerida '" + key + "' en application.properties");
        }

        return value.trim();
    }

    /**
     * Carga application.properties en el contexto.
     *
     * @return true si se cargó bien; false si falló (el motivo ya queda en el log)
     */
    public static boolean execute(MonitorContext context) {

        try {

            LOG.info("Cargando contexto...");

            Config.loadProperties();

            // Opcional: además de la consola, guardar el log en un archivo
            String logFile = Config.prop.getProperty("log.file");
            if (logFile != null && !logFile.trim().isEmpty()) {
                try {
                    Logging.addFile(logFile.trim());
                    LOG.info("Log también en: " + logFile.trim());
                } catch (IOException e) {
                    // Un problema con el log no debe impedir la ejecución
                    LOG.warning("No se pudo abrir el archivo de log '" + logFile.trim() + "': " + e.getMessage());
                }
            }

            context.setHost1(required("server.host1"));
            context.setHost2(required("server.host2"));
            context.setUsername(required("server.user"));
            context.setPrivateKey(required("server.key"));
            context.setScriptDir(required("server.script.dir"));

            String port = required("server.port");
            try {
                context.setPort(Integer.parseInt(port));
            } catch (NumberFormatException e) {
                throw new IllegalStateException(
                    "server.port inválido: '" + port + "' (debe ser un número)");
            }

            // Opcional: si no se define, no se verifica la huella del servidor SSH
            String knownHosts = Config.prop.getProperty("server.known.hosts");
            if (knownHosts != null && !knownHosts.trim().isEmpty()) {
                context.setKnownHosts(knownHosts.trim());
            }

            LOG.info("Host1: " + context.getHost1() + ":" + context.getPort());
            LOG.info("Host2: " + context.getHost2() + ":" + context.getPort());
            LOG.info("Script Dir: " + context.getScriptDir());
            LOG.info("Username: " + context.getUsername());
            LOG.info("Contexto cargado correctamente");

            return true;

        } catch (Exception e) {

            LOG.severe("Error cargando contexto: " + (e.getMessage() != null ? e.getMessage() : e.toString()));
            return false;
        }
    }
}
