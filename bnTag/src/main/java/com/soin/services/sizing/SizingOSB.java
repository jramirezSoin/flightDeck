package com.soin.services.sizing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;

import com.soin.services.excel.ExcelService;

/** Sizing de un proyecto OSB: promedia los recursos .XMLSchema (B15) cuenta transformaciones XQuery + XSL (B20) e indica si usa .jca (B19). */
public class SizingOSB implements SizingProject {

    private static final String SCHEMA_EXT = ".xmlschema";
    private static final String SCHEMA_CELL = "B15";
    private static final String[] TRANSFORM_EXT = { ".xquery", ".xsl", ".xslt" };
    private static final String TRANSFORM_CELL = "B20";
    private static final String JCA_EXT = ".jca";
    private static final String JCA_CELL = "B19";
    private static final String ACTIVITIES_CELL = "B17";
    private static final String SC_CELL = "B22";
    private static final String PA_CELL = "B23";
    private static final String COMP_CELL = "B21";
    private static final String PIPELINE_EXT = ".pipeline";
    private static final String WSDL_EXT = ".wsdl";
    private static final String SYNC_CELL = "B18";

    @Override
    public String actualizarPromedioEsquemas(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.actualizar(jar, xlsx, SCHEMA_EXT, SCHEMA_CELL);
    }

    /** Total de archivos XQuery + XSL del JAR. */
    @Override
    public String actualizarConteoTransformaciones(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.contar(jar, xlsx, TRANSFORM_EXT, TRANSFORM_CELL, "Transformaciones (XQuery + XSL)");
    }


    @Override
    public String actualizarConteoActividades(Path jar, Path xlsx) throws IOException {
        int totalS = 0;
        int totalP = 0;
        int archivos = 0;
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(PIPELINE_EXT)) {
                    continue;
                }
                totalS += contarElementos(jarFile, entry, "route");
                totalS += contarElementos(jarFile, entry, "dynamic-route");
                totalS += contarElementos(jarFile, entry, "wsCallout");
                totalS += contarElementos(jarFile, entry, "javaCallout");
                totalP += contarElementos(jarFile, entry, "publish");
                archivos++;
            }
        }
        ExcelService.setSizingCell(xlsx, ACTIVITIES_CELL, totalS+totalP);
        ExcelService.setSizingCell(xlsx, SC_CELL, totalS);
        ExcelService.setSizingCell(xlsx, PA_CELL, totalP);
        ExcelService.setSizingCell(xlsx, COMP_CELL, ((totalS+totalP)/archivos) > 5 ? "Alta" : ((totalS+totalP)/archivos) > 3 ? "Media" : "Baja");
        return "Invocaciones: " + ACTIVITIES_CELL + " = " + (totalS+totalP) + " (" + archivos + " .bpel)";
    }

    private int contarElementos(JarFile jar, JarEntry entry, String elementName) throws IOException {
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            // Nombre local exacto: no cuenta partnerLinks ni partnerLinkType.
            return doc.getElementsByTagNameNS("*", elementName).getLength();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(entry.getName() + ": no se pudo leer el XML ("
                    + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")", e);
        }
    }

    /** SÍ si el JAR tiene al menos un archivo .jca, si no NO. */
    @Override
    public String actualizarUsoJca(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.existe(jar, xlsx, JCA_EXT, JCA_CELL, "Adaptadores JCA");
    }

    /**
     * Porcentaje de servicios síncronos / asíncronos según los .wsdl del JAR. Se busca ":output"
     * en el texto (sin parsear el XML): si aparece el WSDL es síncrono, si no, asíncrono.
     * Sin .wsdl no se escribe nada.
     */
    @Override
    public String actualizarSync(Path jar, Path xlsx) throws IOException {
        int sincronos = 0;
        int total = 0;
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(WSDL_EXT)) {
                    continue;
                }
                total++;
                if (leerTexto(jarFile, entry).contains(":output")) {
                    sincronos++;
                }
            }
        }
        if (total == 0) {
            return "Sync: sin archivos .wsdl; no se actualiza " + SYNC_CELL;
        }
        long pctSync = Math.round(sincronos * 100.0 / total);
        String valor = pctSync + "% SINCRONOS " + (100 - pctSync) + "% ASINCRONOS";
        ExcelService.setSizingCell(xlsx, SYNC_CELL, valor);
        return "Sync: " + SYNC_CELL + " = " + valor + " (" + total + " .wsdl)";
    }

    private String leerTexto(JarFile jar, JarEntry entry) throws IOException {
        try (InputStream in = jar.getInputStream(entry)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
