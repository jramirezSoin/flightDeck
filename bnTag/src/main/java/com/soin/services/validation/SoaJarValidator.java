package com.soin.services.validation;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
//import org.apache.logging.log4j.LogManager;
//import org.apache.logging.log4j.Logger;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Validaciones del JAR de un SOA (composite.xml). Las reglas se agregan aquí poco a poco. */
public class SoaJarValidator implements JarValidator {

    // Revisión: ver recomendación R11 en bnTag/recomendaciones.txt.

    //private static final Logger LOG = LogManager.getLogger(SoaJarValidator.class.getName());

    private static final String COMPOSITE_FILE = "composite.xml";
    private static final String SCA_NS = "http://xmlns.oracle.com/sca/1.0";
    private static final String UI_NS = "http://xmlns.oracle.com/soa/designer/";

    private static final String EXPECTED_REVISION = "1.0";
    private static final String EXPECTED_VERSION_PREFIX = "12.2.1.4";
    private static final String EXPECTED_AUDIT_LEVEL = "Off";

    private static final String CONN_TIMEOUT = "oracle.webservices.httpConnTimeout";
    private static final String READ_TIMEOUT = "oracle.webservices.httpReadTimeout";
    private static final int REQUIRED_CONN_TIMEOUT = 1000;
    private static final int MAX_READ_TIMEOUT = 10000;

    /** Esquema://, p. ej. http:// o https:// */
    private static final Pattern URL_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://.*");

    @Override
    public List<Error> validate(JarFile jar) {
        List<Error> errors = new ArrayList<>();

        Enumeration<JarEntry> entries = jar.entries();
        while (entries.hasMoreElements()) {
            JarEntry entry = entries.nextElement();
            String n = entry.getName();
            if (!entry.isDirectory() && (n.equals(COMPOSITE_FILE) || n.endsWith("/" + COMPOSITE_FILE))) {
                validateComposite(jar, entry, errors);
            }
        }
        return errors;
    }

    private void validateComposite(JarFile jar, JarEntry entry, List<Error> errors) {
        String name = entry.getName();
        try (InputStream in = jar.getInputStream(entry)) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // El XML viene de un JAR: sin DTD ni entidades externas.
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = factory.newDocumentBuilder().parse(in);
            Element composite = doc.getDocumentElement();

            validateRevision(composite, name, errors); //E27, E28
            validateCompositeProperties(composite, name, errors); 
            validateReferences(composite, name, errors); //E23, E24, E26,
        } catch (Exception e) {
            errors.add(new Error(name + ": no se pudo leer el XML ("
                + (e.getMessage() != null ? e.getMessage() : e.toString()) + ")",null));
        }
    }

    /** Regla: revision del composite debe ser 1.0. */
    private void validateRevision(Element composite, String name, List<Error> errors) {
        String revision = composite.getAttribute("revision");
        if (revision.isEmpty()) {
            errors.add(new Error(name + ": falta el atributo revision del composite", null));
        } else if (!EXPECTED_REVISION.equals(revision)) {
            errors.add(new Error(name + ": revision es '" + revision + "' y debe ser '" + EXPECTED_REVISION + "'", null));
        } //else {
          //  LOG.info("Validación " + name + ": revision = " + revision + " (OK)");
        //}
    }

    /** Reglas: productVersion empieza con 12.2.1.4 y auditLevel es Off (properties del composite). */
    private void validateCompositeProperties(Element composite, String name, List<Error> errors) {
        String version = propertyValue(composite, "productVersion");
        if (version == null) {
            errors.add(new Error(name + ": falta la property productVersion", "E28"));
        } else if (!version.startsWith(EXPECTED_VERSION_PREFIX)) {
            errors.add(new Error(name + ": productVersion es '" + version + "' y debe empezar con '"
                + EXPECTED_VERSION_PREFIX + "'", "E28"));
        } //else {
         //   LOG.info("Validación " + name + ": productVersion = " + version + " (OK)");
       // }

        String audit = propertyValue(composite, "auditLevel");
        if (audit == null) {
            errors.add(new Error(name + ": falta la property auditLevel", "E27"));
        } else if (!EXPECTED_AUDIT_LEVEL.equals(audit)) {
            errors.add(new Error(name + ": auditLevel es '" + audit + "' y debe ser '" + EXPECTED_AUDIT_LEVEL + "'", "E27"));
        } //else {
          //  LOG.info("Validación " + name + ": auditLevel = " + audit + " (OK)");
        //}
    }

    /** Reglas por cada reference: ui:wsdlLocation no es URL y, si tiene binding.ws, los timeouts HTTP. */
    private void validateReferences(Element composite, String name, List<Error> errors) {
        org.w3c.dom.NodeList refs = composite.getElementsByTagNameNS(SCA_NS, "reference");
        for (int i = 0; i < refs.getLength(); i++) {
            Element ref = (Element) refs.item(i);
            String refName = ref.getAttribute("name");
            String where = name + ": reference '" + refName + "'";

            String wsdl = ref.getAttributeNS(UI_NS, "wsdlLocation");
            if (!wsdl.isEmpty() && URL_PATTERN.matcher(wsdl).matches()) {
                errors.add(new Error(where + ": ui:wsdlLocation no debe ser un URL ('" + wsdl + "')", "E26"));
            }

            Element binding = firstChild(ref, "binding.ws");
            if (binding != null) {
                validateTimeouts(binding, where, errors);
            }
        }
    }

    /** httpConnTimeout debe ser 1000 y httpReadTimeout <= 10000. */
    private void validateTimeouts(Element binding, String where, List<Error> errors) {
        String conn = propertyValue(binding, CONN_TIMEOUT);
        if (conn == null) {
            errors.add(new Error(where + ": falta la property " + CONN_TIMEOUT, "E24"));
        } else if (!String.valueOf(REQUIRED_CONN_TIMEOUT).equals(conn)) {
            errors.add(new Error(where + ": " + CONN_TIMEOUT + " es '" + conn + "' y debe ser " + REQUIRED_CONN_TIMEOUT, "E24"));
        } //else {
          //  LOG.info("Validación " + where + ": " + CONN_TIMEOUT + " = " + conn + " (OK)");
       // }

        String read = propertyValue(binding, READ_TIMEOUT);
        if (read == null) {
            errors.add(new Error(where + ": falta la property " + READ_TIMEOUT, "E23"));
            return;
        }
        try {
            if (Integer.parseInt(read) > MAX_READ_TIMEOUT) {
                errors.add(new Error(where + ": " + READ_TIMEOUT + " es '" + read + "' y debe ser <= " + MAX_READ_TIMEOUT, "E23"));
            } //else {
            //    LOG.info("Validación " + where + ": " + READ_TIMEOUT + " = " + read + " (OK)");
           // }
        } catch (NumberFormatException e) {
            errors.add(new Error(where + ": " + READ_TIMEOUT + " '" + read + "' no es un número", "E23"));
        }
    }

    /** Texto de la property hija directa con ese name, o null si no existe. */
    private static String propertyValue(Element parent, String propName) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && SCA_NS.equals(n.getNamespaceURI())
                    && "property".equals(n.getLocalName())
                    && propName.equals(((Element) n).getAttribute("name"))) {
                return n.getTextContent().trim();
            }
        }
        return null;
    }

    /** Primer hijo directo SCA con ese nombre local, o null. */
    private static Element firstChild(Element parent, String localName) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && SCA_NS.equals(n.getNamespaceURI()) && localName.equals(n.getLocalName())) {
                return (Element) n;
            }
        }
        return null;
    }
}
