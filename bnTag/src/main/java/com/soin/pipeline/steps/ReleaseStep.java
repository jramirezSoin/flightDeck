package com.soin.pipeline.steps;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.*;

import com.soin.config.Config;
import com.soin.services.excel.ExcelService;
import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.release.*;

public class ReleaseStep implements PipelineStep {

    // Revisión: ver recomendaciones R1, R3 y R10 en bnTag/recomendaciones.txt.

    private static final Logger LOG = LogManager.getLogger(ReleaseStep.class.getName());

    private DeployTarget target = null;

    public ReleaseStep(DeployTarget target) {
        this.target = target;
    }

    public ReleaseStep() {
    }

    @Override
    @SuppressWarnings("UseSpecificCatch")
    public StepResult execute(PipelineContext context) {
        if ("".equals(context.getRelease())) {
            return StepResult.skipped("Inserción a release no ejecutado porque se no indicó --release");
        }


        try {
            LOG.info("Verificación de release "+context.getRelease());
            Path carpeta = Paths.get(context.getReleaseDir() + "/" + context.getRelease());

            // Al instalar (target != null) el release debe haberse creado antes (control/release.json).
            if (target != null && !ReleaseInfo.exists(context.getReleaseDir(), context.getRelease())) {
                return StepResult.failed("El release " + context.getRelease() + " no existe en "
                    + context.getReleaseDir() + "; créalo primero con --release " + context.getRelease());
            }
            String tipo = (context.isOSB())?"OSB":((context.isSOA())?"SOA":"release");
            CreateRelease.create(context.getRelease(), carpeta,tipo);
            if(target==null){
                // Solo en la primera creación: si el release ya existe, no se pisa lo que se haya editado.
                boolean nuevo = !ReleaseInfo.exists(context.getReleaseDir(), context.getRelease());
                if (nuevo) {
                    actualizarChecklist(context, carpeta);
                }
                ReleaseInfo.writeIfAbsent(context.getReleaseDir(), context.getRelease(), context.getReleaseDescription());
            } else {
                LOG.info("Archivo a copiar "+target.localFile(context));
                Path copiado = copiarArchivo(target.localFile(context), context.getReleaseDir() + "/" + context.getRelease() + "/JARs/" + tipo);
                context.setReleasedJar(copiado.toString());
                ReleaseHistory.recordInstall(context.getReleaseDir(), context.getRelease(), tipo, context.getArchivo(), copiado);
            }
                
            return StepResult.success("Inserción a release ejecutado correctamente");

        } catch (Exception e) {
            return StepResult.failed(
                "Error ejecutando Inserción a release: "
                + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    /** Llena el título del checklist; un problema aquí no debe impedir crear el release. */
    @SuppressWarnings("UseSpecificCatch")
    private void actualizarChecklist(PipelineContext context, Path carpeta) {
        Path xlsx = carpeta.resolve("Documentación")
            .resolve("Checklist_Pases_Produccion_SOA_OSB (" + context.getRelease() + ").xlsx");
        try {
            String responsable = Config.prop.getProperty("release.responsable");
            if (responsable == null || responsable.trim().isEmpty()) {
                responsable = System.getProperty("user.name", "");
            }
            ExcelService.setTitle(xlsx, context.getRelease(), responsable.trim());
        } catch (Exception e) {
            LOG.warn("No se pudo actualizar el checklist " + xlsx + ": "
                + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }

    public static Path copiarArchivo(String origen, String carpetaDestino) throws IOException {
        Path archivoOrigen = Paths.get(origen);
        Path carpeta = Paths.get(carpetaDestino);

        // Crea la carpeta de destino si no existe
        Files.createDirectories(carpeta);

        // Mantiene el mismo nombre del archivo dentro de la carpeta destino
        Path archivoDestino = carpeta.resolve(archivoOrigen.getFileName());

        Files.copy(archivoOrigen, archivoDestino, StandardCopyOption.REPLACE_EXISTING);
        return archivoDestino;
    }

}
