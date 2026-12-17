package com.soin.services.sizing;

import java.io.IOException;
import java.nio.file.Path;

/** Sizing de un proyecto OSB: promedia los recursos .XMLSchema (B15) y cuenta transformaciones XQuery + XSL (B20). */
public class SizingOSB implements SizingProject {

    private static final String SCHEMA_EXT = ".xmlschema";
    private static final String SCHEMA_CELL = "B15";
    private static final String[] TRANSFORM_EXT = { ".xquery", ".xsl", ".xslt" };
    private static final String TRANSFORM_CELL = "B20";

    @Override
    public String actualizarPromedioEsquemas(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.actualizar(jar, xlsx, SCHEMA_EXT, SCHEMA_CELL);
    }

    /** Total de archivos XQuery + XSL del JAR. */
    @Override
    public String actualizarConteoTransformaciones(Path jar, Path xlsx) throws IOException {
        return SchemaAverage.contar(jar, xlsx, TRANSFORM_EXT, TRANSFORM_CELL, "Transformaciones (XQuery + XSL)");
    }
}
