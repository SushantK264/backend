
package com.unitech.masterdata.util;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class ExcelUtil {

    // Read Excel File
    public List<List<String>> readExcel(MultipartFile file) {

        List<List<String>> rows = new ArrayList<>();

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {

            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException(
                        "Excel file does not contain any sheet.");
            }

            Sheet sheet = workbook.getSheetAt(0);

            DataFormatter formatter = new DataFormatter(Locale.US);

            FormulaEvaluator evaluator =
                    workbook.getCreationHelper().createFormulaEvaluator();

            for (Row row : sheet) {

                List<String> values = new ArrayList<>();

                if (row == null || row.getLastCellNum() < 0) {
                    rows.add(values);
                    continue;
                }

                for (int i = 0; i < row.getLastCellNum(); i++) {

                    Cell cell = row.getCell(
                            i,
                            Row.MissingCellPolicy.CREATE_NULL_AS_BLANK
                    );

                    String cellValue =
                            formatter.formatCellValue(cell, evaluator).trim();

                    values.add(cellValue);
                }

                rows.add(values);
            }

            return rows;

        } catch (IllegalArgumentException e) {
            throw e;

        } catch (Exception e) {

            throw new IllegalArgumentException(
                    "Unable to read Excel file: " + e.getMessage(), e);
        }
    }

    // Get Cell Value
    public String getValue(List<String> row, int index) {

        if (row == null || index < 0 || index >= row.size()) {
            return "";
        }

        String value = row.get(index);

        return value == null ? "" : value.trim();
    }

    // Convert Excel Quantity to BigDecimal
    public BigDecimal getQuantity(String value) {

        try {

            if (value == null || value.trim().isEmpty()) {
                throw new IllegalArgumentException(
                        "Component quantity is empty.");
            }

            String cleanValue = value
                    .replace(",", "")
                    .trim();

            return new BigDecimal(cleanValue);

        } catch (NumberFormatException e) {

            throw new IllegalArgumentException(
                    "Invalid component quantity: " + value, e);
        }
    }
}
