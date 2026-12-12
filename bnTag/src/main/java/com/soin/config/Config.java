package com.soin.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Config {

    private static final Logger LOG = LogManager.getLogger(Config.class.getName());

    public static Properties prop = new Properties();
    static final String PROPERTIES_FILE_PATH = "config/application.properties";

    /**
     * Carga application.properties.
     *
     * @throws IOException si el archivo no existe o no se puede leer
     */
    public static void loadProperties() throws IOException {
        File file = new File(PROPERTIES_FILE_PATH);
        LOG.info("Cargando propiedades desde: {}",file.getAbsolutePath());

        try (InputStream input = new FileInputStream(file)) {
            prop.load(input);
        } catch (IOException e) {
            throw new IOException(
                    "No se pudo leer " + file.getAbsolutePath()
                    + " (¿se generó con generate-config.sh?): " + e.getMessage(), e);
        }
    }

}
