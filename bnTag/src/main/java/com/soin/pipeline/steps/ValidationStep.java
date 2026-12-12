package com.soin.pipeline.steps;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.stream.Collectors;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.validation.JarValidator;
import com.soin.services.validation.OsbJarValidator;
import com.soin.services.validation.SoaJarValidator;
import com.soin.services.excel.ExcelService;
import com.soin.services.validation.Error;

/**
 * Valida el JAR que ReleaseStep copió al release. Por ahora imprime su
 * contenido;
 * las reglas de cada tipo (OSB / SOA) viven en services/validation.
 */
public class ValidationStep implements PipelineStep {

    // Revisión: ver recomendaciones R9 y R11 en bnTag/recomendaciones.txt.

    private static final Logger LOG = LogManager.getLogger(ValidationStep.class.getName());

    @Override
    public StepResult execute(PipelineContext context) {
        String jarPath = context.getReleasedJar();
        if (jarPath == null) {
            return StepResult.skipped("No se copió ningún JAR al release; nada que validar");
        }

        JarValidator validator = context.isOSB() ? new OsbJarValidator() : new SoaJarValidator();

        try (JarFile jar = new JarFile(jarPath)) {
            LOG.info("Contenido de " + jarPath + " (" + jar.size() + " archivos)");
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                LOG.info("  " + entries.nextElement().getName());
            }

            List<Error> errors = validator.validate(jar);
            String controlNote = writeControlFile(context, jarPath, errors);
            if (!errors.isEmpty()) {
                return StepResult.failed("Validación con errores: " + errors.stream().map(Error::getError).collect(Collectors.joining(", ")) + controlNote);
            }
            return StepResult.success("Validación ejecutada correctamente (" + jar.size() + " archivos)");

        } catch (Exception e) {
            return StepResult.failed(
                    "Error ejecutando Validación: "
                            + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    /**
     * Deja los errores en <release>/control/<nombre del jar>.error (un error por
     * línea).
     * Sin errores borra el archivo de una ejecución anterior para que no quede
     * desactualizado.
     * Un problema al escribir no cambia el resultado de la validación; solo se
     * avisa.
     *
     * @return texto para agregar al mensaje del step ("" si no hay nada que avisar)
     */
    private String writeControlFile(PipelineContext context, String jarPath, List<Error> errors) {
        try {
            String jarName = Paths.get(jarPath).getFileName().toString();
            String base = jarName.toLowerCase().endsWith(".jar")
                    ? jarName.substring(0, jarName.length() - ".jar".length())
                    : jarName;
            Path controlDir = Paths.get(context.getReleaseDir(), context.getRelease(), "control");
            Path errorFile = controlDir.resolve(base + ".error");
            Path carpeta = Paths.get(context.getReleaseDir() + "/" + context.getRelease());
            normalizeChecklist(context, carpeta);
            if (errors.isEmpty()) {
                Files.deleteIfExists(errorFile);
                return "";
            }
            Files.createDirectories(controlDir);
            Files.write(errorFile, errors.stream().map(Error::getError).collect(Collectors.toList()), StandardCharsets.UTF_8);
            LOG.info("Errores guardados en " + errorFile);
            actualizarChecklist(context, carpeta, errors);
            return " (detalle en " + errorFile + ")";
        } catch (IOException e) {
            LOG.warn("No se pudo escribir el archivo de control: " + e.getMessage());
            return " (no se pudo escribir el archivo de control: " + e.getMessage() + ")";
        }
    }

    @SuppressWarnings("UseSpecificCatch")
    private void actualizarChecklist(PipelineContext context, Path carpeta, List<Error> errors) {
        Path xlsx = carpeta.resolve("Documentación").resolve("Checklist_Pases_Produccion_SOA_OSB (" + context.getRelease() + ").xlsx");
        try {
            ExcelService.setErrors(xlsx, errors, context.isOSB()? "OSB" : "SOA", context.getArchivo());
        } catch (Exception e) {
            LOG.warn("No se pudo actualizar el checklist " + xlsx + ": "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    @SuppressWarnings("UseSpecificCatch")
    private void normalizeChecklist(PipelineContext context, Path carpeta) {
        Path xlsx = carpeta.resolve("Documentación").resolve("Checklist_Pases_Produccion_SOA_OSB (" + context.getRelease() + ").xlsx");
        try {
            ExcelService.normalizeCells(xlsx, context.isOSB()? "OSB" : "SOA", context.getArchivo());
        } catch (Exception e) {
            LOG.warn("No se pudo actualizar el checklist " + xlsx + ": "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
            
        }
    }
}
