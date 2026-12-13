package com.ems.common.util;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/** XLSX exporter using Apache POI. */
public final class ExcelExporter {

    private ExcelExporter() {
    }

    public static byte[] toExcel(String sheetName, List<String> headers, List<List<String>> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(sheetName == null ? "Report" : sheetName);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (List<String> row : rows) {
                Row excelRow = sheet.createRow(r++);
                for (int c = 0; c < row.size(); c++) {
                    Cell cell = excelRow.createCell(c);
                    String value = row.get(c) == null ? "" : row.get(c);
                    // Prevent formula injection in exported spreadsheets
                    if (!value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) {
                        value = "'" + value;
                    }
                    cell.setCellValue(value);
                }
            }
            for (int c = 0; c < headers.size(); c++) {
                sheet.autoSizeColumn(c);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to generate Excel export", e);
        }
    }
}
