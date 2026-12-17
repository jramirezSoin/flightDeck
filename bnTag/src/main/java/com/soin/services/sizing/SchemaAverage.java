package com.soin.services.sizing;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.services.excel.ExcelService;

/** Cálculo compartido del promedio de tamaño de esquemas y escritura en el cuestionario. */
final class SchemaAverage {

    private static final Logger LOG = LogManager.getLogger(SchemaAverage.class.getName());

    private SchemaAverage() {
    }

    /**
     * Promedia el tamaño de las entradas del JAR que terminan en {@code extension} (minúsculas)
     * y lo escribe como texto (ej. "1.5kb") en {@code celda} de la primera hoja del xlsx.
     * Sin esquemas no escribe nada.
     */
    static String actualizar(Path jarPath, Path xlsx, String extension, String celda) throws IOException {
        long total = 0;
        int cantidad = 0;
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(extension)) {
                    continue;
                }
                long size = entry.getSize();
                if (size < 0) {
                    size = 0;
                    try (InputStream in = jar.getInputStream(entry)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            size += n;
                        }
                    }
                }
                total += size;
                cantidad++;
            }
        }

        if (cantidad == 0) {
            LOG.warn("El JAR no tiene archivos " + extension + "; no se actualiza " + celda);
            return "Cuestionario de sizing listo; sin esquemas (" + extension + ") para promediar";
        }

        String promedio = String.format(Locale.ROOT, "%.1fkb", total / 1024.0 / cantidad);
        ExcelService.setSizingCell(xlsx, celda, promedio);
        return "Cuestionario de sizing actualizado: " + celda + " = " + promedio
                + " (" + cantidad + " esquemas)";
    }

    /**
     * Cuenta las entradas del JAR cuyo nombre (en minúsculas) termina en alguna de las
     * extensiones y escribe el total como número en {@code celda}.
     */
    static String contar(Path jarPath, Path xlsx, String[] extensiones, String celda, String etiqueta)
            throws IOException {
        int cantidad = 0;
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().toLowerCase(Locale.ROOT);
                for (String ext : extensiones) {
                    if (name.endsWith(ext)) {
                        cantidad++;
                        break;
                    }
                }
            }
        }
        ExcelService.setSizingCell(xlsx, celda, cantidad);
        return etiqueta + ": " + celda + " = " + cantidad;
    }

    /** Escribe "SÍ" en {@code celda} si el JAR tiene al menos un archivo con la extensión, si no "NO". */
    static String existe(Path jarPath, Path xlsx, String extension, String celda, String etiqueta)
            throws IOException {
        boolean hay = false;
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements() && !hay) {
                JarEntry entry = entries.nextElement();
                hay = !entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(extension);
            }
        }
        String valor = hay ? "SÍ" : "NO";
        ExcelService.setSizingCell(xlsx, celda, valor);
        return etiqueta + ": " + celda + " = " + valor;
    }
}
