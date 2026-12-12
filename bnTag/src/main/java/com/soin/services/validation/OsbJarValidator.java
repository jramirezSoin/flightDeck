package com.soin.services.validation;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
//import org.apache.logging.log4j.LogManager;
//import org.apache.logging.log4j.Logger;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import java.util.Locale;

/** Validaciones del JAR de un OSB. Las reglas se agregan aquí poco a poco. */
public class OsbJarValidator implements JarValidator {

    // Revisión: ver recomendación R11 en bnTag/recomendaciones.txt.

    //private static final Logger LOG = LogManager.getLogger(OsbJarValidator.class.getName());

    private static final String BUSINESS_SERVICE_EXT = ".businessservice";
    private static final String PROXY_SERVICE_EXT = ".proxyservice";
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
    public List<Error> validate(JarFile jar) {
        List<Error> errors = new ArrayList<>();

        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();

            if (entry.isDirectory()) {
                continue;
            }

            String entryName = entry.getName();
            String normalizedName = entryName.toLowerCase(Locale.ROOT);

            validateCorrectFolder(normalizedName, errors); // E38

            // Validar Business Services
            if (normalizedName.endsWith(BUSINESS_SERVICE_EXT)) {
                validateBusinessService(jar, entry, errors);
            } else if (normalizedName.endsWith(PROXY_SERVICE_EXT)) {
                validateProxyService(jar, entry, errors);
            }
        }

        return errors;
    }

    private void validateCorrectFolder(String fileName, List<Error> errors) {

        String normalizedPath = fileName.replace("\\", "/");

        for (Map.Entry<String, String> rule : FILE_FOLDER_RULES.entrySet()) {

            String extension = rule.getKey();
            String folderRegex = rule.getValue();

            if (normalizedPath.toLowerCase(Locale.ROOT).endsWith(extension)) {

                String regex = "(?i)(^|/)(?:" + folderRegex + ")/";

                if (!normalizedPath.matches(".*" + regex + ".*")) {
                    errors.add(new Error("El archivo " + fileName
                            + " debe estar ubicado en una carpeta válida: "
                            + folderRegex.replace("|", ", "), "E38"));
                }

                break;
            }
        }
    }

    private void validateProxyService(JarFile jar, JarEntry entry, List<Error> errors) {
        String name = entry.getName();
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            validateWorkmanager(doc, name, errors); // WM
        } catch (Exception e) {
            errors.add(new Error(name + ": no se pudo leer el XML ("
                    + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")", null));
        }
    }

    private void validateBusinessService(JarFile jar, JarEntry entry, List<Error> errors) {
        String name = entry.getName();
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);

            validateChunkedStreaming(doc, name, errors); // chunks E12, E16
            validateRetry(doc, name, errors); // retry E10, E11, E14, E15, E17, E18
            validateTimeout(doc, name, errors); // timeout E8, E9, E13, E19
            validateWorkmanager(doc, name, errors); // WM
        } catch (Exception e) {
            errors.add(new Error(name + ": no se pudo leer el XML ("
                    + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")", null));
        }
    }

    /** Regla: http:chunked-streaming-mode, si existe, debe ser false. */
    private void validateChunkedStreaming(Document doc, String name, List<Error> errors) {
        expectValue(doc, HTTP_NS, "chunked-streaming-mode", "false", name, errors, "E12");
        expectValue(doc, JCA_NS, "chunked-streaming-mode", "false", name, errors, "E16");
    }

    /**
     * Reglas: tran:retry-count debe ser 0 y tran:retry-interval debe ser 1 (si
     * existen).
     */
    private void validateRetry(Document doc, String name, List<Error> errors) {
        expectValue(doc, TRAN_NS, "retry-count", "0", name, errors, "E10");
        expectValue(doc, TRAN_NS, "retry-interval", "1", name, errors, "E11");
        validateRetryProperties(doc, name, errors); // E17, E18
    }

    private void validateWorkmanager(Document doc, String name, List<Error> errors) {
        expectNoDefault(doc, TRAN_NS, "dispatch-policy", name, errors);
        expectNoDefault(doc, HTTP_NS, "dispatch-policy", name, errors);
        expectNoDefault(doc, JMS_NS, "dispatch-policy", name, errors);
    }

    private void validateTimeout(Document doc, String name, List<Error> errors) {
        expectValue(doc, HTTP_NS, "connection-timeout", "1", name, errors, "E8");
        expectTimeout(doc, HTTP_NS, "timeout", name, errors, "E9");
        expectValue(doc, JMS_NS, "jndi-timeout", "1", name, errors, "E19");
        validateQueryTimeout(doc, name, errors);
    }

    /** Valida que el texto de cada elemento no contenga la palabra "default". */
    private void expectNoDefault(Document doc, String ns, String tag,
            String name, List<Error> errors) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);

        if (nodes.getLength() == 0) {
            // LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }

        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();

            if (value.toLowerCase(Locale.ROOT).contains("default")) {
                errors.add(new Error(name + ": " + tag + " contiene 'default': '" + value + "'", "E32"));
            } // else {
              // LOG.info("Validación " + name + ": " + tag + " no contiene 'default' (OK)");
              // }
        }
    }

    /**
     * Compara el texto de cada elemento con el valor esperado; si no existe, la
     * regla no aplica.
     */
    private void expectValue(Document doc, String ns, String tag, String expected,
            String name, List<Error> errors, String cell) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);
        NodeList providerIds = doc.getElementsByTagNameNS(TRAN_NS, "provider-id");
        String providerId = providerIds.getLength() > 0 ? providerIds.item(0).getTextContent().trim() : "http";
        if ("jca".equals(providerId) && ("E10".equals(cell) || "E11".equals(cell))) {
            cell = "E10".equals(cell) ? "E14" : "E15";
        }
        if (nodes.getLength() == 0) {
            // LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }
        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();
            if (!expected.equals(value)) {
                errors.add(new Error(name + ": " + tag + " es '" + value + "' y debe ser '" + expected + "'", cell));
            } // else {
              // LOG.info("Validación " + name + ": " + tag + " = " + expected + " (OK)");
              // }
        }
    }

    private void expectTimeout(Document doc, String ns, String tag,
            String name, List<Error> errors, String cell) {
        NodeList nodes = doc.getElementsByTagNameNS(ns, tag);
        if (nodes.getLength() == 0) {
            // LOG.info("Validación " + name + ": sin " + tag + ", no aplica");
            return;
        }
        for (int i = 0; i < nodes.getLength(); i++) {
            String value = nodes.item(i).getTextContent().trim();
            try {
                int timeout = Integer.parseInt(value);
                if (timeout > MAX_QUERY_TIMEOUT) {
                    errors.add(new Error(name + ": QueryTimeout es '" + value + "' y debe ser <= " + MAX_QUERY_TIMEOUT,
                            cell));
                } // else {
                  // LOG.info("Validación " + name + ": QueryTimeout = " + value + " (OK)");
                  // }
            } catch (NumberFormatException e) {
                errors.add(new Error(name + ": QueryTimeout '" + value + "' no es un número", cell));
            }
        }
    }

    /** Regla: la property JCA QueryTimeout, si existe, debe ser <= 10. */
    private void validateRetryProperties(Document doc, String name, List<Error> errors) {
        NodeList props = doc.getElementsByTagNameNS(JCA_NS, "endpoint-properties");
        // boolean found = false;
        for (int i = 0; i < props.getLength(); i++) {
            Element prop = (Element) props.item(i);
            String propName = childText(prop, "name");
            String value = childText(prop, "value");
            switch (propName) {
                case "jca.retry.backoff":
                    if (!value.equals("1")) {
                        errors.add(new Error(name + ": " + propName + " es '" + value + "' y debe ser '1'", "E17"));
                        errors.add(new Error("", "E18"));
                    }
                    break;
                case "jca.retry.count":
                    if (!value.equals("1")) {
                        errors.add(new Error(name + ": " + propName + " es '" + value + "' y debe ser '1'", "E17"));
                        errors.add(new Error("", "E18"));
                    }
                    break;
                case "jca.retry.maxInterval":
                    if (!value.equals("2")) {
                        errors.add(new Error(name + ": " + propName + " es '" + value + "' y debe ser '2'", "E17"));
                        errors.add(new Error("", "E18"));
                    }
                    break;
                case "jca.retry.interval":
                    if (!value.equals("1")) {
                        errors.add(new Error(name + ": " + propName + " es '" + value + "' y debe ser '1'", "E17"));
                        errors.add(new Error("", "E18"));
                    }
                    break;
            }
        }
        // if (!found) {
        // LOG.info("Validación " + name + ": sin QueryTimeout, no aplica");
        // }
    }

    /** Regla: la property JCA QueryTimeout, si existe, debe ser <= 10. */
    private void validateQueryTimeout(Document doc, String name, List<Error> errors) {
        NodeList props = doc.getElementsByTagNameNS(JCA_NS, "property");
        // boolean found = false;
        for (int i = 0; i < props.getLength(); i++) {
            Element prop = (Element) props.item(i);
            if (!"QueryTimeout".equals(childText(prop, "name"))) {
                continue;
            }
            // found = true;
            String value = childText(prop, "value");
            try {
                int timeout = Integer.parseInt(value);
                if (timeout > MAX_QUERY_TIMEOUT) {
                    errors.add(new Error(name + ": QueryTimeout es '" + value + "' y debe ser <= " + MAX_QUERY_TIMEOUT,
                            "E13"));
                } // else {
                  // LOG.info("Validación " + name + ": QueryTimeout = " + value + " (OK)");
                  // }
            } catch (NumberFormatException e) {
                errors.add(new Error(name + ": QueryTimeout '" + value + "' no es un número", "E13"));
            }
        }
        // if (!found) {
        // LOG.info("Validación " + name + ": sin QueryTimeout, no aplica");
        // }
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
