package com.soin.services.sizing;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Reglas de sizing de un proyecto ya instalado: modifican el cuestionario de sizing del release.
 * Hay una implementación por tipo (OSB / SOA); cada regla nueva se agrega aquí y en ambas.
 */
public interface SizingProject {

    /**
     * Calcula el tamaño promedio de los esquemas del JAR y lo escribe en el cuestionario.
     *
     * @param jar  JAR instalado (local)
     * @param xlsx cuestionario de sizing del release
     * @return mensaje con el resultado, para el estado del paso
     */
    String actualizarPromedioEsquemas(Path jar, Path xlsx) throws IOException;

    /**
     * Cuenta las transformaciones del JAR y lo escribe en el cuestionario. Solo aplica a OSB;
     * por defecto no hace nada.
     *
     * @return mensaje con el resultado, o null si la regla no aplica a este tipo
     */
    default String actualizarConteoTransformaciones(Path jar, Path xlsx) throws IOException {
        return null;
    }

    /**
     * Cuenta los elementos partnerLink de los .bpel del JAR y lo escribe en el cuestionario.
     * Solo aplica a SOA; por defecto no hace nada.
     *
     * @return mensaje con el resultado, o null si la regla no aplica a este tipo
     */
    default String actualizarConteoPartnerLinks(Path jar, Path xlsx) throws IOException {
        return null;
    }

        default String actualizarSync(Path jar, Path xlsx) throws IOException {
        return null;
    }


    default String actualizarConteoActividades(Path jar, Path xlsx) throws IOException {
        return null;
    }

    /**
     * Indica en el cuestionario si el JAR tiene al menos un archivo .jca (SÍ / NO). Solo aplica
     * a OSB; por defecto no hace nada.
     *
     * @return mensaje con el resultado, o null si la regla no aplica a este tipo
     */
    default String actualizarUsoJca(Path jar, Path xlsx) throws IOException {
        return null;
    }
}
