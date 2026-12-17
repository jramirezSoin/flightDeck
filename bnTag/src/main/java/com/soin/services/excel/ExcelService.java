package com.soin.services.excel;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.List;
import java.util.Arrays;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellReference;
import com.soin.services.validation.Error;
import org.apache.poi.ss.usermodel.FormulaEvaluator;

/**
 * Edición del Checklist_Pases_Produccion_SOA_OSB del release (el xlsx no debe
 * estar cifrado).
 */
public class ExcelService {

    private static final Logger LOG = LogManager.getLogger(ExcelService.class.getName());
    private static final String NO_CUMPLE = "No cumple";
    private static final String CUMPLE = "Cumple";
    private static final String NO_APLICA = "No aplica";


    /**
     * Llena el título de la hoja 1: servicio/pase (B4), responsable (B5) y fecha de
     * revisión (F4).
     */
    public static void setTitle(Path file, String releaseName, String responsable) throws IOException {
        String fecha = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM/dd"));

        // Se escribe a un temporal y luego se reemplaza, para no dejar el xlsx truncado
        // si algo falla.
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

    /**
     * Escribe un valor de texto en una celda de la primera hoja del cuestionario de sizing.
     * Se guarda vía temporal para no dejar el xlsx truncado si algo falla.
     */
    public static void setSizingCell(Path file, String cellRef, String value) throws IOException {
        writeSizing(file, cellRef, value, null);
    }

    /** Igual que {@link #setSizingCell(Path, String, String)} pero con un valor numérico. */
    public static void setSizingCell(Path file, String cellRef, double value) throws IOException {
        writeSizing(file, cellRef, null, value);
    }

    private static void writeSizing(Path file, String cellRef, String text, Double number) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), "sizing-", ".tmp");
        try {
            try (InputStream in = Files.newInputStream(file);
                    Workbook wb = WorkbookFactory.create(in)) {
                Sheet sheet = wb.getSheetAt(0);
                if (number == null) {
                    updateCell(sheet, cellRef, text);
                } else {
                    CellReference ref = new CellReference(cellRef);
                    Row row = sheet.getRow(ref.getRow());
                    if (row == null) {
                        row = sheet.createRow(ref.getRow());
                    }
                    Cell cell = row.getCell(ref.getCol());
                    if (cell == null) {
                        cell = row.createCell(ref.getCol());
                    }
                    cell.setCellValue(number);
                }
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    wb.write(out);
                }
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("Sizing actualizado: " + file + " (" + cellRef + " = " + (number == null ? text : number) + ")");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public static void normalizeCells(Path file, String serviceType, String servicio) throws IOException {
        // Se escribe a un temporal y luego se reemplaza, para no dejar el xlsx truncado
        // si algo falla.
        Path tmp = Files.createTempFile(file.getParent(), "checklist-", ".tmp");
        String soaStatus = serviceType.equals("SOA") ? CUMPLE : NO_APLICA;
        String osbStatus = serviceType.equals("OSB") ? CUMPLE : NO_APLICA;
        try {
            try (InputStream in = Files.newInputStream(file);
                    Workbook wb = WorkbookFactory.create(in)) {

                Sheet sheet = wb.getSheet(servicio);
                if (sheet == null) {
                    sheet = wb.getSheetAt(0);
                    int clonedIndex = wb.getSheetIndex(sheet);
                    Sheet newSheet = wb.cloneSheet(clonedIndex);
                    LOG.info("Sheet "+servicio+" "+wb.getSheetIndex(newSheet));
                    wb.setSheetName(wb.getSheetIndex(newSheet), servicio);
                    String sheetName = newSheet.getSheetName();
                    wb.setSheetOrder(sheetName, 0);

                    int sheetIndex = wb.getSheetIndex("Hoja1");
                    if (sheetIndex != -1) {
                        LOG.info("Borra Hoja1");
                        wb.removeSheetAt(sheetIndex);
                        sheet = wb.getSheetAt(1);
                        int row = 3;

                        for(int i=0; i<5; i++){
                            Cell cell = sheet.getRow(row++).getCell(1);
                            cell.setCellFormula("0");
                        }
                    }
                    List<String> SOA_CELLS = Arrays.asList(
                            "E23", "E24", "E25", "E26", "E27", "E28", "E29", "E30", "E31");

                    List<String> OSB_CELLS = Arrays.asList(
                            "E8", "E9", "E10", "E11", "E12", "E13", "E14", "E15",
                            "E16", "E17", "E18", "E19", "E20", "E21", "E22",
                            "E32", "E38");
                    for (String cellRef : SOA_CELLS) {
                        updateCell(newSheet, cellRef, soaStatus);
                    }
                    for (String cellRef : OSB_CELLS) {
                        updateCell(newSheet, cellRef, osbStatus);
                    }
                    sheet = wb.getSheet("Resumen");

                    int row = 3;
                    Cell cell = sheet.getRow(row++).getCell(1);
                    cell.setCellFormula(cell.getCellFormula()+ "+COUNTA("+servicio+"!E8:E53)");

                    for(String estado : Arrays.asList("Pendiente","Cumple","No cumple","No aplica")){
                        cell = sheet.getRow(row++).getCell(1);
                        cell.setCellFormula(cell.getCellFormula()+ "+COUNTIF("+servicio+"!E8:E53,\""+estado+"\")");
                    }


                }

                try (OutputStream out = Files.newOutputStream(tmp)) {
                    wb.write(out);
                }
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            LOG.info("Normalización realizada: " + file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    public static void setErrors(Path file, List<Error> errors, String serviceType, String servicio)
            throws IOException {
        // Se escribe a un temporal y luego se reemplaza, para no dejar el xlsx truncado
        // si algo falla.
        Path tmp = Files.createTempFile(file.getParent(), "checklist-", ".tmp");
        try {
            try (InputStream in = Files.newInputStream(file);
                    Workbook wb = WorkbookFactory.create(in)) {

                Sheet sheet = wb.getSheet(servicio);
                if (sheet != null) {

                    for (Error error : errors) {
                        if (error.getCell() != null && !error.getCell().isEmpty())
                            updateCell(sheet, error.getCell(), NO_CUMPLE);
                    }

                    FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
                    sheet = wb.getSheet("Resumen");
                    int row = 3;
                    Cell cell = sheet.getRow(row++).getCell(1);
                    evaluator.evaluateFormulaCell(cell);

                    for(int i=0; i<4; i++){
                        cell = sheet.getRow(row++).getCell(1);
                        evaluator.evaluateFormulaCell(cell);
                    }

                } else {
                    LOG.warn("No se encontró la hoja " + servicio
                            + " en el checklist, no se pueden escribir los errores");
                    throw new IOException("No se encontró la hoja " + servicio + " en el checklist");
                }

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

    /**
     * Escribe texto en la celda (la crea si no existe; conserva el estilo si ya
     * existía).
     */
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
 