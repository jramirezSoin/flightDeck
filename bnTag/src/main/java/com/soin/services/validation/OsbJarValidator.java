package com.soin.services.validation;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Logger;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import java.util.Locale;
import java.util.Map;

/** Validaciones del JAR de un OSB. Las reglas se agregan aquí poco a poco. */
public class OsbJarValidator implements JarValidator {

    private static final Logger LOG = Logger.getLogger(OsbJarValidator.class.getName());

    private static final String BUSINESS_SERVICE_EXT = ".businessservice";
    private static final String HTTP_NS = "http://www.bea.com/wli/sb/transports/http";
    private static final String TRAN_NS = "http://www.bea.com/wli/sb/transports";
    private static final String JCA_NS = "http://www.bea.com/wli/sb/transports/jca";
    private static final String JMS_NS = "http://www.bea.com/wli/sb/transports/jms";
    private static final int MAX_QUERY_TIMEOUT = 10;

    private static final Map<String, String> FILE_FOLDER_RULES = new LinkedHashMap<>();

    static {
        FILE_FOLDER_RULES.put(".wsdl", "WSDLs|WSDL");
        FILE_FOLDER_RULES.put(".xmlschema", "Schemas|XSDs|XSD");
        FILE_FOLDER_RULES.put(".wadl", "WADLs|WADL");
        FILE_FOLDER_RULES.put(".xquery", "Transformations|Transformaciones|Transformacion");
        FILE_FOLDER_RULES.put(".jca", "JCAs|JCA");
        FILE_FOLDER_RULES.put(".proxyservice", "ProxyServices|ProxyService");
        FILE_FOLDER_RULES.put(".pipeline", "Pipelines|Pipeline");
        FILE_FOLDER_RULES.put(".dvm", "DVMs|DVM");
        FILE_FOLDER_RULES.put(".businessservice", "BusinessServices|BusinessService");
    }

    @Override
    public List<String> validate(JarFile jar) {
        List<String> errors = new ArrayList<>();

        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();

            if (entry.isDirectory()) {
                continue;
            }

            String entryName = entry.getName();
            String normalizedName = entryName.toLowerCase(Locale.ROOT);

            validateCorrectFolder(normalizedName, errors);

            // Validar Business Services
            if (normalizedName.endsWith(BUSINESS_SERVICE_EXT)) {
                validateBusinessService(jar, entry, errors);
            }
        }

        return errors;
    }

    private void validateCorrectFolder(String fileName, List<String> errors) {

        String normalizedPath = fileName.replace("\\", "/");

        for (Map.Entry<String, String> rule : FILE_FOLDER_RULES.entrySet()) {

            String extension = rule.getKey();
            String folderRegex = rule.getValue();

            if (normalizedPath.toLowerCase(Locale.ROOT).endsWith(extension)) {

                String regex = "(?i)(^|/)(?:" + folderRegex + ")/";

                if (!normalizedPath.matches(".*" + regex + ".*")) {
                    errors.add("El archivo " + fileName
                            + " debe estar ubicado en una carpeta válida: "
                            + folderRegex.replace("|", ", "));
                }

                break;
            }
        }
    }

    private void validateBusinessService(JarFile jar, JarEntry entry, List<String> errors) {
        String name = entry.getName();
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);

            validateChunkedStreaming(doc, name, errors);
            validateRetry(doc, name, errors);
            validateTimeout(doc, name, errors);
            validateWorkmanager(doc, name, errors);
        } catch (Exception e) {
            errors.add(name + ": no se pudo leer el XML ("
                    + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")");
        }
    }

    /** Regla: http:chunked-streaming-mode, si existe, debe ser false. */
    private void validateChunkedStreaming(Document doc, String name, List<String> errors) {
        expectValue(doc, HTTP_NS, "chunked-streaming-mode", "false", name, errors);
    }

    /**
     * Reglas: tran:retry-count debe ser 0 y tran:retry-interval debe ser 1 (si
     * existen).
     */
    private void validateRetry(Document doc, String name, List<String> errors) {
        expectValue(doc, TRAN_NS, "retry-count", "0", name, errors);
        expectValue(doc, TRAN_NS, "retry-interval", "1", name, errors);
    }

    private void validateWorkmanager(Document doc, String name, List<String> errors) {
        expectNoDefault(doc, TRAN_NS, "dispatch-policy", name, errors);
        expectNoDefault(doc, HTTP_NS, "dispatch-policy", name, errors);
        expectNoDefault(doc, JMS_NS, "dispatch-policy", name, errors);
    }

    private void validateTimeout(Document doc, String name, List<String> errors) {
        expectValue(doc, HTTP_NS, "connection-timeout", "1", name, errors);
        expectTimeout(doc, HTTP_NS, "timeout", name, errors);
        expectValue(doc, JMS_NS, "jndi-timeout", "1", name, errors);
        validateQueryTimeout(doc, name, errors);
    }

    /** Valida que el texto de cada elemento no contenga la palabra "default". */
    private void expectNoDefault(Document doc, String ns, String tag,
            String name, List<String> errors) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);

        if (nodes.getLength() == 0) {
            //LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }

        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();

            if (value.toLowerCase(Locale.ROOT).contains("default")) {
                errors.add(name + ": " + tag + " contiene 'default': '" + value + "'");
            } //else {
                //LOG.info("Validación " + name + ": " + tag + " no contiene 'default' (OK)");
           // }
        }
    }

    /**
     * Compara el texto de cada elemento con el valor esperado; si no existe, la
     * regla no aplica.
     */
    private void expectValue(Document doc, String ns, String tag, String expected,
            String name, List<String> errors) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);
        if (nodes.getLength() == 0) {
            //LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }
        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();
            if (!expected.equals(value)) {
                errors.add(name + ": " + tag + " es '" + value + "' y debe ser '" + expected + "'");
            } //else {
               // LOG.info("Validación " + name + ": " + tag + " = " + expected + " (OK)");
           // }
        }
    }

    private void expectTimeout(Document doc, String ns, String tag,
            String name, List<String> errors) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);
        if (nodes.getLength() == 0) {
            //LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }
        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();
            try {
                int timeout = Integer.parseInt(value);
                if (timeout > MAX_QUERY_TIMEOUT) {
                    errors.add(name + ": QueryTimeout es '" + value + "' y debe ser <= " + MAX_QUERY_TIMEOUT);
                } //else {
                   // LOG.info("Validación " + name + ": QueryTimeout = " + value + " (OK)");
               // }
            } catch (NumberFormatException e) {
                errors.add(name + ": QueryTimeout '" + value + "' no es un número");
            }
        }
    }

    /** Regla: la property JCA QueryTimeout, si existe, debe ser <= 10. */
    private void validateQueryTimeout(Document doc, String name, List<String> errors) {
        NodeList props = doc.getElementsByTagNameNS(JCA_NS, "property");
        //boolean found = false;
        for (int i = 0; i < props.getLength(); i++) {
            Element prop = (Element) props.item(i);
            if (!"QueryTimeout".equals(childText(prop, "name"))) {
                continue;
            }
            //found = true;
            String value = childText(prop, "value");
            try {
                int timeout = Integer.parseInt(value);
                if (timeout > MAX_QUERY_TIMEOUT) {
                    errors.add(name + ": QueryTimeout es '" + value + "' y debe ser <= " + MAX_QUERY_TIMEOUT);
                } //else {
                  //  LOG.info("Validación " + name + ": QueryTimeout = " + value + " (OK)");
               // }
            } catch (NumberFormatException e) {
                errors.add(name + ": QueryTimeout '" + value + "' no es un número");
            }
        }
        //if (!found) {
        //    LOG.info("Validación " + name + ": sin QueryTimeout, no aplica");
        //}
    }

    /** Texto del primer hijo directo jca:<tag> de parent, o "" si no existe. */
    private static String childText(Element parent, String tag) {
        NodeList children = parent.getElementsByTagNameNS(JCA_NS, tag);
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i).getParentNode() == parent) {
                return children.item(i).getTextContent().trim();
            }
        }
        return "";
    }
}
