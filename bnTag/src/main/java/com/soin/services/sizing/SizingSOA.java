package com.soin.services.sizing;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;

import com.soin.services.excel.ExcelService;

/**
 * Sizing de un proyecto SOA: promedia los archivos .xsd (B11) y cuenta los partnerLink de los
 * .bpel (B15).
 */
public class SizingSOA implements SizingProject {

    private static final String SCHEMA_EXT = ".xsd";
    private static final String SCHEMA_CELL = "B11";
    private static final String BPEL_EXT = ".bpel";
    private static final String PARTNER_LINK_CELL = "B15";

    @Override
    public String actualizarPromedioEsquemas(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.actualizar(jar, xlsx, SCHEMA_EXT, SCHEMA_CELL);
    }

    /** Total de elementos partnerLink (con cualquier prefijo) en todos los .bpel del JAR. */
    @Override
    public String actualizarConteoPartnerLinks(Path jar, Path xlsx) throws IOException {
        int total = 0;
        int archivos = 0;
        try (JarFile jarFile = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = jarFile.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(BPEL_EXT)) {
                    continue;
                }
                total += contarPartnerLinks(jarFile, entry);
                archivos++;
            }
        }
        ExcelService.setSizingCell(xlsx, PARTNER_LINK_CELL, total);
        return "PartnerLinks: " + PARTNER_LINK_CELL + " = " + total + " (" + archivos + " .bpel)";
    }

    private int contarPartnerLinks(JarFile jar, JarEntry entry) throws IOException {
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            // Nombre local exacto: no cuenta partnerLinks ni partnerLinkType.
            return doc.getElementsByTagNameNS("*", "partnerLink").getLength();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(entry.getName() + ": no se pudo leer el XML ("
                    + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")", e);
        }
    }
}
