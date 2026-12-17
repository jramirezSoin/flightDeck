package com.soin.pipeline.steps;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.soin.pipeline.PipelineContext;
import com.soin.pipeline.PipelineStep;
import com.soin.pipeline.StepResult;
import com.soin.services.release.CreateRelease;
import com.soin.services.sizing.SizingOSB;
import com.soin.services.sizing.SizingProject;
import com.soin.services.sizing.SizingSOA;

/**
 * Sizing del proyecto instalado. Corre después del import al servidor y solo si la instalación
 * es parte de un release y, en OSB, si se compiló el proyecto completo (--project sin --skipCompile).
 * En SOA no hay compilación ni --project: basta con que haya release.
 *
 * Por ahora crea el cuestionario de sizing (BNCR_Cuestionario_SIZING_<OSB|SOA>_v1.3) en la carpeta
 * Documentación del release; si ya existe no se copia de nuevo. Luego, siempre, escribe en la primera
 * hoja el tamaño promedio de los esquemas del JAR (texto tipo "1.5kb"). Las reglas que modifican el
 * sizing viven en services/sizing (SizingProject, con SizingOSB y SizingSOA); este paso solo orquesta.
 */
public class SizingStep implements PipelineStep {

    private static final Logger LOG = LogManager.getLogger(SizingStep.class.getName());

    private static final String TEMPLATE_DIR = "/templates/Release_Template/Documentación/";
    private static final String PLACEHOLDER_NAME = "{NAME}";

    @Override
    @SuppressWarnings("UseSpecificCatch")
    public StepResult execute(PipelineContext context) {
        String release = context.getRelease();
        if (release == null || release.isEmpty()) {
            return StepResult.skipped("Sizing no ejecutado: la instalación no es parte de un release");
        }

        if (context.isOSB() && !(context.isProject() && context.isCompile())) {
            return StepResult.skipped("Sizing no ejecutado: no se compiló el proyecto completo");
        }

        try {
            String tipo = context.isOSB() ? "OSB" : "SOA";
            String plantilla = "BNCR_Cuestionario_SIZING_" + tipo + "_v1.3 (" + PLACEHOLDER_NAME + ").xlsx";
            Path destino = Paths.get(context.getReleaseDir(), release, "Documentación")
                    .resolve(plantilla.replace(PLACEHOLDER_NAME, context.getArchivo()));

            if (Files.exists(destino)) {
                LOG.info("El cuestionario de sizing ya existe: " + destino);
            } else {
                try (InputStream in = CreateRelease.class.getResourceAsStream(TEMPLATE_DIR + plantilla)) {
                    if (in == null) {
                        return StepResult.failed("No se encontró la plantilla " + TEMPLATE_DIR + plantilla);
                    }
                    Files.createDirectories(destino.getParent());
                    Files.copy(in, destino);
                }
                LOG.info("Cuestionario de sizing creado: " + destino);
            }

            // Sizing corre antes de ReleaseStep: se lee el JAR local, no el copiado al release.
            DeployTarget target = context.isOSB() ? DeployTarget.OSB : DeployTarget.SOA;
            Path jarPath = Paths.get(target.localFile(context));
            if (!Files.isRegularFile(jarPath)) {
                return StepResult.failed("No se encontró el JAR para calcular el sizing: " + jarPath);
            }

            SizingProject sizing = context.isOSB() ? new SizingOSB() : new SizingSOA();
            String mensaje = sizing.actualizarPromedioEsquemas(jarPath, destino);
            String transformaciones = sizing.actualizarConteoTransformaciones(jarPath, destino);
            if (transformaciones != null) {
                mensaje += "; " + transformaciones;
            }
            String jca = sizing.actualizarUsoJca(jarPath, destino);
            if (jca != null) {
                mensaje += "; " + jca;
            }
            String partnerLinks = sizing.actualizarConteoPartnerLinks(jarPath, destino);
            if (partnerLinks != null) {
                mensaje += "; " + partnerLinks;
            }
            String sync = sizing.actualizarSync(jarPath, destino);
            if (sync != null) {
                mensaje += "; " + sync;
            }
            String actividades = sizing.actualizarConteoActividades(jarPath, destino);
            if (actividades != null) {
                mensaje += "; " + actividades;
            }
            
            return StepResult.success(mensaje);

        } catch (Exception e) {
            return StepResult.failed("Error ejecutando Sizing: "
                    + (e.getMessage() != null ? e.getMessage() : e.toString()));
        }
    }
}
