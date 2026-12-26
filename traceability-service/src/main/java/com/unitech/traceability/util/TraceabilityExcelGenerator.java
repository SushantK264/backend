package com.unitech.traceability.util;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.unitech.traceability.entity.FinishedProduct;
import com.unitech.traceability.entity.GenealogyLink;

@Component
public class TraceabilityExcelGenerator {

    private final ZoneId plantZone;
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    public TraceabilityExcelGenerator(@Value("${app.plant.timezone:Asia/Kolkata}") String plantTimezone) {
        this.plantZone = ZoneId.of(plantTimezone);
    }

    public byte[] generateExcel(FinishedProduct fp) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Genealogy");

            CellStyle headerStyle = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            headerStyle.setFont(bold);

            int r = 0;
            Row title = sheet.createRow(r++);
            title.createCell(0).setCellValue("UNITECH Traceability Report - " + fp.getProductUid());
            Row meta = sheet.createRow(r++);
            meta.createCell(0).setCellValue("Main QR: " + fp.getMainQrId()
                    + " | Panel: " + fp.getPanelNumber()
                    + " | Plant: " + fp.getPlantNumber()
                    + " | BOM: " + fp.getBomNumber() + " (" + fp.getBomRevision() + ")"
                    + " | QA Checked By: " + (fp.getQaInspector() != null ? fp.getQaInspector() : "-")
                    + " | Delivery: " + ("DELIVERED".equalsIgnoreCase(fp.getDeliveryStatus())
                        ? (fp.getCustomerName() + " | By: " + fp.getDeliveredBy() + " | Ref: " + fp.getDeliveryReferenceNumber())
                        : "Not Delivered Yet")
                    + " | Generated: " + dtf.format(Instant.now().atZone(plantZone)));
            r++;

            Row head = sheet.createRow(r++);
            String[] cols = {"Item #", "Component #", "Description", "Required Qty", "Assigned Qty", "UoM", "Station", "Component QR ID", "Store Ref", "Scanned By", "Scanned At", "QA Checked By"};
            for (int i = 0; i < cols.length; i++) {
                var c = head.createCell(i);
                c.setCellValue(cols[i]);
                c.setCellStyle(headerStyle);
            }

            for (GenealogyLink link : fp.getGenealogyLinks()) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(link.getItemNumber());
                row.createCell(1).setCellValue(link.getComponentNumber());
                row.createCell(2).setCellValue(link.getComponentDescription());
                row.createCell(3).setCellValue(link.getRequiredQty().doubleValue());
                row.createCell(4).setCellValue(link.getAssignedQty().doubleValue());
                row.createCell(5).setCellValue(link.getUnit());
                row.createCell(6).setCellValue(link.getStationName() != null ? link.getStationName() : "-");
                row.createCell(7).setCellValue(link.getQrCodeId());
                row.createCell(8).setCellValue(link.getStoreIssueRef() != null ? link.getStoreIssueRef() : "-");
                row.createCell(9).setCellValue(link.getScannedBy() != null ? link.getScannedBy() : "-");
                row.createCell(10).setCellValue(link.getScannedAt() != null ? dtf.format(link.getScannedAt().atZone(plantZone)) : "-");
                row.createCell(11).setCellValue(fp.getQaInspector() != null ? fp.getQaInspector() : "-");
            }

            for (int i = 0; i < cols.length; i++) {
                sheet.autoSizeColumn(i);
            }

            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate Excel traceability report", ex);
        }
    }
}
