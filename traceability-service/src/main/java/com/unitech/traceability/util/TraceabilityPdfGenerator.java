package com.unitech.traceability.util;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.unitech.traceability.client.TraceabilityIntegrationClient.QaInspectionInfo;
import com.unitech.traceability.entity.ComponentReplacement;
import com.unitech.traceability.entity.FinishedProduct;
import com.unitech.traceability.entity.GenealogyLink;

@Component
public class TraceabilityPdfGenerator {

    private final QRCodeUtil qrCodeUtil;
    private final FinalQrPayloadBuilder qrPayloadBuilder;
    private final ZoneId plantZone;
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z");

    public TraceabilityPdfGenerator(
            QRCodeUtil qrCodeUtil,
            @Value("${app.plant.timezone:Asia/Kolkata}") String plantTimezone) {
        this.qrCodeUtil = qrCodeUtil;
        this.qrPayloadBuilder = new FinalQrPayloadBuilder(plantTimezone);
        this.plantZone = ZoneId.of(plantTimezone);
    }

    public byte[] generatePdf(FinishedProduct fp, List<QaInspectionInfo> qaHistory) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 45, 92));
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, new Color(15, 45, 92));
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, new Color(50, 60, 75));
            Font valFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.BLACK);
            Font thFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8f, Color.WHITE);
            Font tdFont = FontFactory.getFont(FontFactory.HELVETICA, 8f, Color.BLACK);

            // Top Banner Table with Title + Main QR
            PdfPTable headerTable = new PdfPTable(new float[]{4.5f, 1.2f});
            headerTable.setWidthPercentage(100);

            PdfPCell titleCell = new PdfPCell();
            titleCell.setBorder(Rectangle.BOTTOM);
            titleCell.setBorderColor(new Color(15, 45, 92));
            titleCell.setPaddingBottom(8);
            titleCell.addElement(new Paragraph("UNI-TECH AUTOMATION PVT.LTD — PRODUCT TRACEABILITY REPORT", titleFont));
            titleCell.addElement(new Paragraph(
                    "Product # (Serial): " + fp.getProductUid()
                            + "   |   Panel #: " + fp.getPanelNumber()
                            + "   |   Final QR ID: " + fp.getMainQrId()
                            + "   |   Generated: " + formatInstant(Instant.now()),
                    subtitleFont));
            headerTable.addCell(titleCell);

            PdfPCell qrCell = new PdfPCell();
            qrCell.setBorder(Rectangle.BOTTOM);
            qrCell.setBorderColor(new Color(15, 45, 92));
            qrCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            qrCell.setPaddingBottom(4);
            Image qrImg = Image.getInstance(qrCodeUtil.generateQRCodePng(qrPayloadBuilder.buildPayload(fp)));
            qrImg.scaleAbsolute(68, 68);
            qrImg.setAlignment(Element.ALIGN_RIGHT);
            qrCell.addElement(qrImg);
            headerTable.addCell(qrCell);
            doc.add(headerTable);

            // Header Product Summary (Product, Store, Production, Quality & Delivery)
            Paragraph p1 = new Paragraph("1. Product Header Details (Manufacturing, Quality & Delivery)", sectionFont);
            p1.setSpacingBefore(10);
            p1.setSpacingAfter(4);
            doc.add(p1);

            PdfPTable meta = new PdfPTable(new float[]{1.25f, 2f, 1.25f, 2f, 1.25f, 2f});
            meta.setWidthPercentage(100);
            addMetaPair(meta, "Product # (Serial)", fp.getProductUid(), labelFont, valFont);
            addMetaPair(meta, "Panel Number", fp.getPanelNumber(), labelFont, valFont);
            addMetaPair(meta, "Request ID", fp.getProductionOrderNumber(), labelFont, valFont);
            addMetaPair(meta, "BOM / Revision", fp.getBomNumber() + " (v" + safe(fp.getBomRevision()) + ")", labelFont, valFont);
            addMetaPair(meta, "Plant", fp.getPlantNumber(), labelFont, valFont);
            addMetaPair(meta, "Mfg Date", formatInstant(fp.getCreatedAt()), labelFont, valFont);
            addMetaPair(meta, "Store Issued By", safe(fp.getStoreIssuedBy()), labelFont, valFont);
            addMetaPair(meta, "Store Issued At", formatInstant(fp.getStoreIssuedAt()), labelFont, valFont);
            addMetaPair(meta, "Assembled By", formatAssemblersSummary(fp), labelFont, valFont);
            addMetaPair(meta, "Quality Checked By", safe(fp.getQaInspector()), labelFont, valFont);
            addMetaPair(meta, "QA Status / Insp #", fp.getQaStatus() + " (" + safe(fp.getLatestInspectionNumber()) + ")", labelFont, valFont);
            addMetaPair(meta, "QA Checked At", formatInstant(fp.getQaInspectedAt()), labelFont, valFont);
            addMetaPair(meta, "Delivery Status", safe(fp.getDeliveryStatus()), labelFont, valFont);
            addMetaPair(meta, "Delivered To", safe(fp.getCustomerName()), labelFont, valFont);
            addMetaPair(meta, "Delivered By / Date", safe(fp.getDeliveredBy()) + " @ " + formatInstant(fp.getDeliveryDate()), labelFont, valFont);
            addMetaPair(meta, "Delivery Ref #", safe(fp.getDeliveryReferenceNumber()), labelFont, valFont);
            addMetaPair(meta, "Final QR ID", fp.getMainQrId(), labelFont, valFont);
            addMetaPair(meta, "Prod Completed", formatInstant(fp.getProductionCompletedAt()), labelFont, valFont);
            doc.add(meta);

            // Component Genealogy Table right below Product Header
            Paragraph p2 = new Paragraph("2. Child Parts Information (" + (fp.getGenealogyLinks() != null ? fp.getGenealogyLinks().size() : 0) + " Parts — Station, Assembler & Quality Verification)", sectionFont);
            p2.setSpacingBefore(12);
            p2.setSpacingAfter(4);
            doc.add(p2);

            PdfPTable compTable = new PdfPTable(new float[]{0.5f, 1.4f, 1.1f, 1.8f, 0.7f, 0.6f, 1.0f, 1.6f, 1.2f, 0.9f});
            compTable.setWidthPercentage(100);
            String[] headers = {"Item", "Child Part QR ID", "Component ID", "Description", "Qty", "UoM", "Station", "Assembled By / At", "Quality Checked By", "Status"};
            for (String h : headers) {
                PdfPCell c = new PdfPCell(new Phrase(h, thFont));
                c.setBackgroundColor(new Color(15, 45, 92));
                c.setPadding(5);
                compTable.addCell(c);
            }

            boolean alt = false;
            for (GenealogyLink link : fp.getGenealogyLinks()) {
                Color bg = alt ? new Color(244, 247, 252) : Color.WHITE;
                alt = !alt;
                addCell(compTable, link.getItemNumber(), tdFont, bg);
                addCell(compTable, link.getQrCodeId(), tdFont, bg);
                addCell(compTable, link.getComponentNumber(), tdFont, bg);
                addCell(compTable, link.getComponentDescription(), tdFont, bg);
                addCell(compTable, link.getAssignedQty().stripTrailingZeros().toPlainString(), tdFont, bg);
                addCell(compTable, link.getUnit(), tdFont, bg);
                addCell(compTable, safe(link.getStationName()), tdFont, bg);
                addCell(compTable, safe(link.getScannedBy()) + " / " + formatInstant(link.getScannedAt()), tdFont, bg);
                addCell(compTable, safe(fp.getQaInspector()) + " (Verified)", tdFont, bg);
                addCell(compTable, safe(link.getLifecycleStatus()), tdFont, bg);
            }
            doc.add(compTable);

            // QA History
            Paragraph p3 = new Paragraph("3. QA Inspection History", sectionFont);
            p3.setSpacingBefore(12);
            p3.setSpacingAfter(4);
            doc.add(p3);

            PdfPTable qaTable = new PdfPTable(new float[]{0.6f, 1.3f, 0.8f, 1.1f, 1.2f, 1.6f, 2.5f});
            qaTable.setWidthPercentage(100);
            for (String h : new String[]{"Attempt", "Inspection #", "Result", "Disposition", "Inspector", "Inspected At", "Remarks"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, thFont));
                c.setBackgroundColor(new Color(38, 70, 115));
                c.setPadding(4);
                qaTable.addCell(c);
            }
            if (qaHistory != null && !qaHistory.isEmpty()) {
                for (QaInspectionInfo qi : qaHistory) {
                    addCell(qaTable, String.valueOf(qi.attemptNumber()), tdFont, Color.WHITE);
                    addCell(qaTable, qi.inspectionNumber(), tdFont, Color.WHITE);
                    addCell(qaTable, qi.result(), tdFont, Color.WHITE);
                    addCell(qaTable, qi.disposition(), tdFont, Color.WHITE);
                    addCell(qaTable, qi.inspectorId(), tdFont, Color.WHITE);
                    addCell(qaTable, formatInstant(qi.inspectedAt()), tdFont, Color.WHITE);
                    addCell(qaTable, safe(qi.remarks()), tdFont, Color.WHITE);
                }
            } else {
                addCell(qaTable, "1", tdFont, Color.WHITE);
                addCell(qaTable, safe(fp.getLatestInspectionNumber()), tdFont, Color.WHITE);
                addCell(qaTable, fp.getQaStatus(), tdFont, Color.WHITE);
                addCell(qaTable, "RELEASE", tdFont, Color.WHITE);
                addCell(qaTable, safe(fp.getQaInspector()), tdFont, Color.WHITE);
                addCell(qaTable, formatInstant(fp.getQaInspectedAt()), tdFont, Color.WHITE);
                addCell(qaTable, "Final QA PASS recorded", tdFont, Color.WHITE);
            }
            doc.add(qaTable);

            if (fp.getReplacements() != null && !fp.getReplacements().isEmpty()) {
                Paragraph p4 = new Paragraph("4. After-Delivery Child Part Replacements", sectionFont);
                p4.setSpacingBefore(12);
                p4.setSpacingAfter(4);
                doc.add(p4);

                PdfPTable replTable = new PdfPTable(new float[]{1.4f, 1.4f, 1.1f, 1.4f, 1.0f, 1.1f, 2.0f});
                replTable.setWidthPercentage(100);
                for (String h : new String[]{"Original Child Part", "Replacement Part", "Component #", "Date", "Replaced By", "Service Ref", "Reason"}) {
                    PdfPCell c = new PdfPCell(new Phrase(h, thFont));
                    c.setBackgroundColor(new Color(146, 64, 14));
                    c.setPadding(4);
                    replTable.addCell(c);
                }
                for (ComponentReplacement rep : fp.getReplacements()) {
                    addCell(replTable, rep.getOriginalChildPartId(), tdFont, Color.WHITE);
                    addCell(replTable, rep.getReplacementChildPartId(), tdFont, Color.WHITE);
                    addCell(replTable, rep.getReplacementComponentId(), tdFont, Color.WHITE);
                    addCell(replTable, formatInstant(rep.getReplacementDate()), tdFont, Color.WHITE);
                    addCell(replTable, safe(rep.getReplacedBy()), tdFont, Color.WHITE);
                    addCell(replTable, safe(rep.getServiceReference()), tdFont, Color.WHITE);
                    addCell(replTable, safe(rep.getReplacementReason()), tdFont, Color.WHITE);
                }
                doc.add(replTable);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate traceability PDF report", ex);
        }
    }

    public byte[] generateFinalStickerPdf(FinishedProduct fp) {
        float widthPt = 100f * 72f / 25.4f;
        float heightPt = 20f * 72f / 25.4f;
        float tableWidth = widthPt - 8f;
        float cellHeight = heightPt - 5f;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(new Rectangle(widthPt, heightPt), 4f, 4f, 2f, 2f);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.8f, new Color(15, 23, 42));
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.0f, Color.BLACK);
            Font regFont = FontFactory.getFont(FontFactory.HELVETICA, 5.8f, Color.BLACK);

            float rightW = heightPt - 2f;
            float leftW = tableWidth - rightW;
            PdfPTable stickerBox = new PdfPTable(new float[]{leftW, rightW});
            stickerBox.setTotalWidth(tableWidth);
            stickerBox.setLockedWidth(true);
            stickerBox.setHorizontalAlignment(PdfPTable.ALIGN_CENTER);

            PdfPCell leftCell = new PdfPCell();
            leftCell.setFixedHeight(cellHeight);
            leftCell.setPaddingLeft(3f);
            leftCell.setPaddingRight(3f);
            leftCell.setPaddingTop(1f);
            leftCell.setPaddingBottom(1f);
            leftCell.setVerticalAlignment(PdfPCell.ALIGN_MIDDLE);
            leftCell.setBorder(Rectangle.NO_BORDER);

            Paragraph co = new Paragraph("UNI-TECH Automation Pvt.Ltd — FINAL", headerFont);
            co.setLeading(7.6f);
            leftCell.addElement(co);

            Paragraph l1 = new Paragraph("PANEL: " + safe(fp.getPanelNumber()) + "  |  QA: " + safe(fp.getQaInspector()), boldFont);
            l1.setLeading(7.2f);
            leftCell.addElement(l1);

            Paragraph l2 = new Paragraph("PROD #: " + safe(fp.getProductUid()), regFont);
            l2.setLeading(7.0f);
            leftCell.addElement(l2);

            int parts = fp.getGenealogyLinks() != null ? fp.getGenealogyLinks().size() : 0;
            Paragraph l3 = new Paragraph("PARTS: " + parts + "  |  UID: " + safe(fp.getMainQrId()), boldFont);
            l3.setLeading(7.2f);
            leftCell.addElement(l3);

            PdfPCell rightCell = new PdfPCell();
            rightCell.setFixedHeight(cellHeight);
            rightCell.setPadding(1.5f);
            rightCell.setVerticalAlignment(PdfPCell.ALIGN_MIDDLE);
            rightCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            rightCell.setBorder(Rectangle.NO_BORDER);

            Image qrImg = Image.getInstance(qrCodeUtil.generateQRCodePng(qrPayloadBuilder.buildPayload(fp)));
            qrImg.scaleToFit(heightPt - 9f, heightPt - 9f);
            rightCell.addElement(qrImg);

            stickerBox.addCell(leftCell);
            stickerBox.addCell(rightCell);
            doc.add(stickerBox);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to generate 100x20mm final product sticker PDF", ex);
        }
    }

    private void addMetaPair(PdfPTable table, String label, String val, Font lf, Font vf) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, lf));
        c1.setBackgroundColor(new Color(236, 241, 248));
        c1.setPadding(4);
        PdfPCell c2 = new PdfPCell(new Phrase(val, vf));
        c2.setPadding(4);
        table.addCell(c1);
        table.addCell(c2);
    }

    private void addCell(PdfPTable table, String text, Font f, Color bg) {
        PdfPCell c = new PdfPCell(new Phrase(text != null ? text : "", f));
        c.setBackgroundColor(bg);
        c.setPadding(4);
        table.addCell(c);
    }

    private String formatInstant(Instant instant) {
        if (instant == null) {
            return "-";
        }
        return dtf.format(instant.atZone(plantZone));
    }

    private String safe(String val) {
        return val != null && !val.isBlank() ? val : "-";
    }

    private String formatAssemblersSummary(FinishedProduct fp) {
        Map<String, Set<String>> stationsByOp = new LinkedHashMap<>();
        if (fp.getGenealogyLinks() != null) {
            for (GenealogyLink link : fp.getGenealogyLinks()) {
                if (link.getScannedBy() != null && !link.getScannedBy().isBlank()) {
                    String op = link.getScannedBy().trim();
                    String st = link.getStationName() != null && !link.getStationName().isBlank()
                            ? link.getStationName().trim() : "General";
                    stationsByOp.computeIfAbsent(op, k -> new LinkedHashSet<>()).add(st);
                }
            }
        }
        if (stationsByOp.isEmpty()) {
            return safe(fp.getProductionOperator());
        }
        List<String> parts = new java.util.ArrayList<>();
        for (var entry : stationsByOp.entrySet()) {
            parts.add(entry.getKey() + " (" + String.join(", ", entry.getValue()) + ")");
        }
        return String.join("; ", parts);
    }
}
