package com.soin.services.excel;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellReference;

/** Edición del Checklist_Pases_Produccion_SOA_OSB del release (el xlsx no debe estar cifrado). */
public class ExcelService {

    private static final Logger LOG = Logger.getLogger(ExcelService.class.getName());

    /** Llena el título de la hoja 1: servicio/pase (B4), responsable (B5) y fecha de revisión (F4). */
    public static void setTitle(Path file, String releaseName, String responsable) throws IOException {
        String fecha = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));

        // Se escribe a un temporal y luego se reemplaza, para no dejar el xlsx truncado si algo falla.
        Path tmp = Files.createTempFile(file.getParent(), "checklist-", ".tmp");
        try {
            try (InputStream in = Files.newInputStream(file);
                 Workbook wb = WorkbookFactory.create(in)) {

                Sheet sheet = wb.getSheetAt(0);
                updateCell(sheet, "B4", releaseName);
                updateCell(sheet, "B5", responsable);
                updateCell(sheet, "F4", fecha);

                try (OutputStream out = Files.newOutputStream(tmp)) {
                    wb.write(out);
                }
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("Checklist actualizado: " + file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Escribe texto en la celda (la crea si no existe; conserva el estilo si ya existía). */
    public static void updateCell(Sheet sheet, String cellReference, String value) {
        CellReference ref = new CellReference(cellReference);

        Row row = sheet.getRow(ref.getRow());
        if (row == null) {
            row = sheet.createRow(ref.getRow());
        }
        Cell cell = row.getCell(ref.getCol());
        if (cell == null) {
            cell = row.createCell(ref.getCol());
        }
        cell.setCellValue(value);
    }

}
