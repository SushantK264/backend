package com.unitech.masterdata.service;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.awt.print.PrinterJob;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;
import javax.print.PrintService;
import javax.print.PrintServiceLookup;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.unitech.masterdata.client.MasterIntegrationClient;
import com.unitech.masterdata.dto.StickerPrintRequest;
import com.unitech.masterdata.entity.Bom;
import com.unitech.masterdata.entity.BomItem;
import com.unitech.masterdata.entity.PrinterConfiguration;
import com.unitech.masterdata.entity.StickerPrintHistory;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.BomItemRepository;
import com.unitech.masterdata.repository.BomRepository;
import com.unitech.masterdata.repository.PrinterConfigurationRepository;
import com.unitech.masterdata.repository.StickerPrintHistoryRepository;
import com.unitech.masterdata.util.QRCodeUtil;

@Service
public class StickerPrintService {

    private static final String DEFAULT_CONFIG_NAME = "DEFAULT_THERMAL";
    private static final String COMPANY_HEADER = "UNI-TECH Automation Pvt.Ltd";
    private static final Set<String> DISCRETE_PIECE_UNITS = Set.of(
            "NO", "NOS", "PC", "PCS", "PCE", "EA", "EACH",
            "UNIT", "UNITS", "U", "SET", "SETS", "PAIR", "PAIRS",
            "PKT", "PACK", "PACKS", "BOX", "BOXES", "KIT", "KITS",
            "BAG", "BAGS", "CARD", "NUM", "QTY"
    );

    private final StickerPrintHistoryRepository historyRepository;
    private final PrinterConfigurationRepository printerConfigRepository;
    private final BomRepository bomRepository;
    private final BomItemRepository bomItemRepository;
    private final MasterAuditService auditService;
    private final MasterIntegrationClient integrationClient;
    private final QRCodeUtil qrCodeUtil;

    public record StickerSpec(
            String companyName,
            String panelNumber,
            String componentId,
            String description,
            String quantityText,
            String qrCodeId,
            byte[] qrPngBytes) {}

    public record ConnectedPrinterInfo(
            boolean connected,
            String printerName,
            String portName,
            List<String> availablePhysicalPrinters) {}

    @Autowired
    public StickerPrintService(
            StickerPrintHistoryRepository historyRepository,
            PrinterConfigurationRepository printerConfigRepository,
            BomRepository bomRepository,
            BomItemRepository bomItemRepository,
            MasterAuditService auditService,
            MasterIntegrationClient integrationClient,
            QRCodeUtil qrCodeUtil) {
        this.historyRepository = historyRepository;
        this.printerConfigRepository = printerConfigRepository;
        this.bomRepository = bomRepository;
        this.bomItemRepository = bomItemRepository;
        this.auditService = auditService;
        this.integrationClient = integrationClient;
        this.qrCodeUtil = qrCodeUtil;
    }

    @Transactional
    public List<StickerPrintHistory> recordPrint(StickerPrintRequest req, String actor) {
        String printType = req.getPrintType().trim().toUpperCase();
        boolean isReprint = printType.startsWith("REPRINT");
        if (isReprint && (req.getReprintReason() == null || req.getReprintReason().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Reprint reason is required when reprinting QR stickers.");
        }

        PrinterConfiguration config = getOrCreatePrinterConfig();
        String printerName = (req.getPrinterName() != null && !req.getPrinterName().isBlank())
                ? req.getPrinterName().trim()
                : config.getPrinterModel();

        List<StickerPrintHistory> savedLogs = new ArrayList<>();
        String resolvedRequestNo = req.getRequestNumber();
        String panelNumber = "";
        String bomNumber = "";

        for (String qrId : req.getQrCodeIds()) {
            BomItem item = bomItemRepository.findByQrCodeId(qrId.trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QR_NOT_FOUND",
                            "Child Part QR not found: " + qrId));
            Bom bom = item.getBom();
            bomNumber = bom.getBomNumber();
            panelNumber = bom.getPanelNumber();

            long existingPrints = historyRepository.countByQrCodeId(item.getQrCodeId());
            int copyNo = (int) existingPrints + 1;

            StickerPrintHistory entry = new StickerPrintHistory();
            entry.setBomId(bom.getId());
            entry.setBomNumber(bom.getBomNumber());
            entry.setPanelNumber(bom.getPanelNumber());
            entry.setRequestNumber(resolvedRequestNo);
            entry.setQrCodeId(item.getQrCodeId());
            entry.setComponentNumber(item.getComponentNumber());
            entry.setPrintType(existingPrints > 0 && !isReprint ? "REPRINT_" + printType : printType);
            entry.setCopyNumber(copyNo);
            entry.setReprintReason(req.getReprintReason() != null ? req.getReprintReason().trim() : null);
            entry.setPrinterName(printerName);
            entry.setPrintedBy(actor != null ? actor : "SYSTEM");
            savedLogs.add(historyRepository.save(entry));
        }

        String action = isReprint ? "STICKER_REPRINTED" : "STICKER_PRINTED";
        auditService.record(actor, action, "STICKER", bomNumber,
                "Printed " + savedLogs.size() + " sticker(s) (" + printType + ")");
        if (integrationClient != null) {
            integrationClient.emitAuditEvent(
                    action, null, null, resolvedRequestNo, null, panelNumber,
                    savedLogs.size() + " QR sticker(s) (" + printType + ") on " + printerName);
        }
        return savedLogs;
    }

    public ConnectedPrinterInfo getPrinterStatus() {
        PrinterConfiguration cfg = getOrCreatePrinterConfig();
        return detectConnectedPhysicalPrinter(cfg);
    }

    @Transactional
    public Map<String, Object> smartPrintBomStickers(Long bomId, String requestNumber, String actor) {
        Bom bom = bomRepository.findById(bomId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found: " + bomId));
        PrinterConfiguration cfg = getOrCreatePrinterConfig();
        List<StickerSpec> specs = buildBomStickerSpecs(bom, cfg);
        ConnectedPrinterInfo printer = detectConnectedPhysicalPrinter(cfg);

        boolean printedToHardware = false;
        String usedPrinter = null;
        if (printer.connected() && printer.printerName() != null) {
            printedToHardware = tryDirectPrintToWindowsPrinter(specs, printer.printerName(), cfg);
            if (printedToHardware) {
                usedPrinter = printer.printerName();
            }
        }

        try {
            List<String> qrIds = bom.getItems().stream().map(BomItem::getQrCodeId).toList();
            if (!qrIds.isEmpty()) {
                StickerPrintRequest logReq = new StickerPrintRequest();
                logReq.setBomId(bom.getId());
                logReq.setRequestNumber(requestNumber);
                logReq.setPrintType(printedToHardware
                        ? (specs.size() > 1 ? "PRINT_ALL" : "INDIVIDUAL")
                        : "DOWNLOAD_PDF");
                logReq.setPrinterName(usedPrinter != null ? usedPrinter : "PDF_100X20MM");
                logReq.setQrCodeIds(qrIds);
                recordPrint(logReq, actor);
            }
        } catch (Exception ignored) {
            // Non-blocking audit logging
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("mode", printedToHardware ? "PRINTED" : "DOWNLOAD_PDF");
        res.put("printed", printedToHardware);
        res.put("printerName", usedPrinter);
        res.put("stickerCount", specs.size());
        res.put("panelNumber", bom.getPanelNumber());
        res.put("widthMm", cfg.getWidthMm() != null ? cfg.getWidthMm() : 100);
        res.put("heightMm", cfg.getHeightMm() != null ? cfg.getHeightMm() : 20);
        return res;
    }

    public Map<String, Object> smartPrintCustomSticker(Map<String, Object> body, String actor) {
        PrinterConfiguration cfg = getOrCreatePrinterConfig();
        String qrText = body.get("qrText") != null ? String.valueOf(body.get("qrText")).trim() : "";
        if (qrText.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "QR content is required");
        }
        String company = body.get("companyName") != null ? String.valueOf(body.get("companyName")).trim() : COMPANY_HEADER + " — FINAL";
        String panel = body.get("panelNumber") != null ? String.valueOf(body.get("panelNumber")).trim() : "-";
        String compId = body.get("componentId") != null ? String.valueOf(body.get("componentId")).trim() : "QA APPROVED";
        String desc = body.get("description") != null ? String.valueOf(body.get("description")).trim() : "";
        String qty = body.get("quantityText") != null ? String.valueOf(body.get("quantityText")).trim() : "1";
        String displayUid = body.get("displayId") != null ? String.valueOf(body.get("displayId")).trim() : qrText;

        byte[] qrBytes = Base64.getDecoder().decode(qrCodeUtil.generateQRCode(qrText, 220, 1));
        List<StickerSpec> specs = List.of(new StickerSpec(
                cfg.isShowCompanyHeader() ? company : "",
                panel,
                compId,
                desc,
                qty,
                displayUid,
                qrBytes
        ));

        ConnectedPrinterInfo printer = detectConnectedPhysicalPrinter(cfg);
        boolean printed = false;
        String usedPrinter = null;
        if (printer.connected() && printer.printerName() != null) {
            printed = tryDirectPrintToWindowsPrinter(specs, printer.printerName(), cfg);
            if (printed) usedPrinter = printer.printerName();
        }

        if (integrationClient != null) {
            integrationClient.emitAuditEvent(
                    printed ? "FINAL_STICKER_PRINTED" : "FINAL_STICKER_PDF",
                    null, null, null, null, panel,
                    (printed ? "Printed final sticker on " + usedPrinter : "Downloaded 100x20mm final sticker PDF")
                            + " (" + displayUid + ")");
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("mode", printed ? "PRINTED" : "DOWNLOAD_PDF");
        res.put("printed", printed);
        res.put("printerName", usedPrinter);
        res.put("stickerCount", 1);
        res.put("widthMm", cfg.getWidthMm() != null ? cfg.getWidthMm() : 100);
        res.put("heightMm", cfg.getHeightMm() != null ? cfg.getHeightMm() : 20);
        return res;
    }

    /**
     * Generates an exact thermal sticker PDF with 1 QR sticker per page at the configured size (default 100mm x 20mm).
     */
    @Transactional(readOnly = true)
    public byte[] generateStickersPdf(Long bomId) {
        Bom bom = bomRepository.findById(bomId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "BOM not found: " + bomId));
        PrinterConfiguration cfg = getOrCreatePrinterConfig();
        List<StickerSpec> specs = buildBomStickerSpecs(bom, cfg);
        return renderSpecsToExactSizePdf(specs, cfg);
    }

    private List<StickerSpec> buildBomStickerSpecs(Bom bom, PrinterConfiguration cfg) {
        List<StickerSpec> specs = new ArrayList<>();
        for (BomItem item : bom.getItems()) {
            int copies = 1;
            BigDecimal qty = item.getQuantity();
            if (item.isBatchQr() && supportsDuplicateQr(qty, item.getUnit())) {
                copies = Math.min(500, Math.max(1, qty.intValue()));
            }
            byte[] qrBytes = Base64.getDecoder().decode(qrCodeUtil.generateQRCode(item.getQrCodeId(), 220, 1));
            String qtyText = (qty != null ? qty.stripTrailingZeros().toPlainString() : "1")
                    + " " + (item.getUnit() != null ? item.getUnit() : "");

            for (int c = 0; c < copies; c++) {
                specs.add(new StickerSpec(
                        cfg.isShowCompanyHeader() ? COMPANY_HEADER : "",
                        bom.getPanelNumber(),
                        item.getComponentNumber(),
                        item.getDescription(),
                        qtyText.trim(),
                        item.getQrCodeId(),
                        qrBytes
                ));
            }
        }
        return specs;
    }

    private byte[] renderSpecsToExactSizePdf(List<StickerSpec> specs, PrinterConfiguration cfg) {
        float widthMm = cfg.getWidthMm() != null && cfg.getWidthMm() > 0 ? cfg.getWidthMm() : 100f;
        float heightMm = cfg.getHeightMm() != null && cfg.getHeightMm() > 0 ? cfg.getHeightMm() : 20f;
        float widthPt = widthMm * 72f / 25.4f;
        float heightPt = heightMm * 72f / 25.4f;
        float tableWidth = Math.max(80f, widthPt - 8f);
        float cellHeight = Math.max(24f, heightPt - 5f);
        float qrMaxPt = Math.max(20f, heightPt - 9f);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(new Rectangle(widthPt, heightPt), 4f, 4f, 2f, 2f);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.8f, new Color(15, 23, 42));
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.0f, Color.BLACK);
            Font regFont = FontFactory.getFont(FontFactory.HELVETICA, 5.8f, Color.BLACK);

            boolean first = true;
            for (StickerSpec spec : specs) {
                if (!first) {
                    doc.newPage();
                }
                first = false;

                float rightW = Math.min(tableWidth * 0.25f, heightPt - 2f);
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

                if (spec.companyName() != null && !spec.companyName().isBlank()) {
                    Paragraph co = new Paragraph(truncate(spec.companyName(), 42), headerFont);
                    co.setLeading(7.6f);
                    leftCell.addElement(co);
                }
                Paragraph line1 = new Paragraph(
                        "PANEL: " + truncate(spec.panelNumber(), 20) + "  |  COMP: " + truncate(spec.componentId(), 22),
                        boldFont);
                line1.setLeading(7.2f);
                leftCell.addElement(line1);

                Paragraph line2 = new Paragraph(truncate(spec.description(), 46), regFont);
                line2.setLeading(7.0f);
                leftCell.addElement(line2);

                Paragraph line3 = new Paragraph(
                        "QTY: " + truncate(spec.quantityText(), 14) + "  |  UID: " + truncate(spec.qrCodeId(), 26),
                        boldFont);
                line3.setLeading(7.2f);
                leftCell.addElement(line3);

                PdfPCell rightCell = new PdfPCell();
                rightCell.setFixedHeight(cellHeight);
                rightCell.setPadding(1.5f);
                rightCell.setVerticalAlignment(PdfPCell.ALIGN_MIDDLE);
                rightCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                rightCell.setBorder(Rectangle.NO_BORDER);

                Image qrImg = Image.getInstance(spec.qrPngBytes());
                qrImg.scaleToFit(qrMaxPt, qrMaxPt);
                rightCell.addElement(qrImg);

                stickerBox.addCell(leftCell);
                stickerBox.addCell(rightCell);
                doc.add(stickerBox);
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PDF_GENERATION_FAILED",
                    "Failed to generate " + (int) widthMm + "x" + (int) heightMm + "mm sticker PDF: " + ex.getMessage());
        }
    }

    private ConnectedPrinterInfo detectConnectedPhysicalPrinter(PrinterConfiguration cfg) {
        List<String> onlineNames = new ArrayList<>();
        String preferredName = null;
        String preferredPort = null;
        String configuredModel = cfg.getPrinterModel() != null ? cfg.getPrinterModel().toLowerCase() : "";

        try {
            Process proc = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-Command",
                    "Get-CimInstance Win32_Printer | ForEach-Object { \"$($_.Name)`t$($_.Default)`t$($_.WorkOffline)`t$($_.PrinterStatus)`t$($_.DetectedErrorState)`t$($_.PortName)\" }"
            ).redirectErrorStream(true).start();

            List<String> lines = new ArrayList<>();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = br.readLine()) != null) {
                    if (!l.isBlank()) lines.add(l);
                }
            }
            if (!proc.waitFor(4, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return new ConnectedPrinterInfo(false, null, null, List.of());
            }

            for (String line : lines) {
                String[] parts = line.split("\t", -1);
                if (parts.length < 6) continue;
                String name = parts[0].trim();
                boolean isDefault = "True".equalsIgnoreCase(parts[1].trim());
                boolean workOffline = "True".equalsIgnoreCase(parts[2].trim());
                String statusStr = parts[3].trim(); // 3=Idle, 4=Printing, 1=Other, 2=Unknown, 7=Offline
                String errStateStr = parts[4].trim(); // 0=NoError, 1=Other, 2=Unknown, 4=NoToner/Paper, etc.
                String port = parts[5].trim();

                if (isVirtualPrinter(name, port)) continue;
                if (workOffline) continue;
                if ("7".equals(statusStr) || "5".equals(errStateStr) || "6".equals(errStateStr)
                        || "9".equals(errStateStr) || "10".equals(errStateStr)) {
                    continue;
                }

                onlineNames.add(name);
                boolean matchesModel = (!configuredModel.isBlank() && configuredModel.contains("zebra") && name.toLowerCase().contains("zebra"))
                        || name.toLowerCase().contains("zebra")
                        || name.toLowerCase().contains("zdesigner")
                        || name.toLowerCase().contains("zd230")
                        || (!configuredModel.isBlank() && name.toLowerCase().contains(configuredModel));
                if (preferredName == null || matchesModel || (isDefault && !preferredName.toLowerCase().contains("zebra"))) {
                    preferredName = name;
                    preferredPort = port;
                }
            }
        } catch (Exception ignored) {
            return new ConnectedPrinterInfo(false, null, null, List.of());
        }

        return new ConnectedPrinterInfo(!onlineNames.isEmpty(), preferredName, preferredPort, onlineNames);
    }

    private boolean isVirtualPrinter(String name, String port) {
        String n = name != null ? name.toLowerCase() : "";
        String p = port != null ? port.toLowerCase() : "";
        if (p.startsWith("portprompt:") || p.equals("nul:") || p.startsWith("shrfax:")
                || p.equals("file:") || p.startsWith("xpsport:") || p.contains("onenote")) {
            return true;
        }
        return n.contains("print to pdf") || n.contains("xps document writer") || n.contains("onenote")
                || n.equals("fax") || n.contains("send to") || n.contains("cutepdf")
                || n.contains("foxit") || n.contains("adobe pdf") || n.contains("pdfcreator");
    }

    private boolean tryDirectPrintToWindowsPrinter(List<StickerSpec> specs, String targetPrinterName, PrinterConfiguration cfg) {
        if (specs.isEmpty()) return false;
        try {
            PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
            PrintService target = null;
            for (PrintService ps : services) {
                if (ps.getName().equalsIgnoreCase(targetPrinterName)) {
                    target = ps;
                    break;
                }
            }
            if (target == null) return false;

            float widthMm = cfg.getWidthMm() != null && cfg.getWidthMm() > 0 ? cfg.getWidthMm() : 100f;
            float heightMm = cfg.getHeightMm() != null && cfg.getHeightMm() > 0 ? cfg.getHeightMm() : 20f;
            double widthPt = widthMm * 72.0 / 25.4;
            double heightPt = heightMm * 72.0 / 25.4;
            double offsetXPt = (cfg.getOffsetXMm() != null ? cfg.getOffsetXMm().doubleValue() : 0.0) * 72.0 / 25.4;
            double offsetYPt = (cfg.getOffsetYMm() != null ? cfg.getOffsetYMm().doubleValue() : 0.0) * 72.0 / 25.4;

            PrinterJob job = PrinterJob.getPrinterJob();
            job.setPrintService(target);
            job.setJobName("UNITECH QR Stickers (" + specs.size() + ")");

            PageFormat pf = job.defaultPage();
            Paper paper = new Paper();
            paper.setSize(widthPt, heightPt);
            paper.setImageableArea(0, 0, widthPt, heightPt);
            pf.setPaper(paper);
            pf.setOrientation(PageFormat.PORTRAIT);

            List<BufferedImage> qrImages = new ArrayList<>(specs.size());
            for (StickerSpec spec : specs) {
                qrImages.add(ImageIO.read(new ByteArrayInputStream(spec.qrPngBytes())));
            }

            Printable printable = (graphics, pageFormat, pageIndex) -> {
                if (pageIndex < 0 || pageIndex >= specs.size()) {
                    return Printable.NO_SUCH_PAGE;
                }
                StickerSpec spec = specs.get(pageIndex);
                BufferedImage qr = qrImages.get(pageIndex);
                Graphics2D g2 = (Graphics2D) graphics;
                g2.translate(pageFormat.getImageableX() + offsetXPt, pageFormat.getImageableY() + offsetYPt);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(Color.BLACK);

                int qrSize = (int) Math.round(heightPt - 8);
                int qrX = (int) Math.round(widthPt - qrSize - 5);
                int qrY = (int) Math.round((heightPt - qrSize) / 2.0);
                if (qr != null) {
                    g2.drawImage(qr, qrX, qrY, qrSize, qrSize, null);
                }

                int leftMaxW = qrX - 8;
                int x = 6;
                int y = 11;
                if (spec.companyName() != null && !spec.companyName().isBlank()) {
                    g2.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 7));
                    g2.drawString(truncate(spec.companyName(), 40), x, y);
                    g2.setStroke(new BasicStroke(0.5f));
                    g2.drawLine(x, y + 2, x + leftMaxW, y + 2);
                    y += 10;
                } else {
                    y = 14;
                }
                g2.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 6));
                g2.drawString("PANEL: " + truncate(spec.panelNumber(), 18) + " | COMP: " + truncate(spec.componentId(), 18), x, y);
                y += 9;
                g2.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN, 6));
                g2.drawString(truncate(spec.description(), 44), x, y);
                y += 9;
                g2.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 6));
                g2.drawString("QTY: " + truncate(spec.quantityText(), 14) + " | UID: " + truncate(spec.qrCodeId(), 24), x, y);
                return Printable.PAGE_EXISTS;
            };

            job.setPrintable(printable, pf);
            job.print();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean supportsDuplicateQr(BigDecimal qty, String unit) {
        if (qty == null || qty.stripTrailingZeros().scale() > 0) return false;
        if (qty.compareTo(BigDecimal.valueOf(2)) < 0) return false;
        if (unit == null) return false;
        String norm = unit.trim().toUpperCase().replaceAll("\\.+$", "");
        return DISCRETE_PIECE_UNITS.contains(norm);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() > max ? t.substring(0, max - 3) + "..." : t;
    }

    @Transactional(readOnly = true)
    public List<StickerPrintHistory> getHistoryByBom(Long bomId) {
        if (!bomRepository.existsById(bomId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "BOM not found: " + bomId);
        }
        return historyRepository.findByBomIdOrderByPrintedAtDesc(bomId);
    }

    @Transactional(readOnly = true)
    public List<StickerPrintHistory> getHistoryByQr(String qrCodeId) {
        return historyRepository.findByQrCodeIdOrderByPrintedAtDesc(qrCodeId);
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getPrintCountsByBom(Long bomId) {
        List<StickerPrintHistory> hist = historyRepository.findByBomIdOrderByPrintedAtDesc(bomId);
        Map<String, Long> counts = new LinkedHashMap<>();
        for (StickerPrintHistory h : hist) {
            counts.merge(h.getQrCodeId(), 1L, Long::sum);
        }
        return counts;
    }

    @Transactional
    public PrinterConfiguration getOrCreatePrinterConfig() {
        return printerConfigRepository.findByConfigName(DEFAULT_CONFIG_NAME)
                .orElseGet(() -> printerConfigRepository.save(new PrinterConfiguration()));
    }

    @Transactional
    public PrinterConfiguration updatePrinterConfig(Map<String, Object> body, String actor) {
        PrinterConfiguration cfg = getOrCreatePrinterConfig();
        if (body.get("printerModel") != null) {
            cfg.setPrinterModel(String.valueOf(body.get("printerModel")).trim());
        }
        if (body.get("paperMode") != null) {
            String mode = String.valueOf(body.get("paperMode")).trim().toLowerCase();
            if (!"thermal".equals(mode) && !"sheet".equals(mode)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                        "paperMode must be 'thermal' or 'sheet'");
            }
            cfg.setPaperMode(mode);
        }
        if (body.get("dpi") != null) {
            cfg.setDpi(Integer.parseInt(String.valueOf(body.get("dpi"))));
        }
        if (body.get("widthMm") != null) {
            cfg.setWidthMm(Integer.parseInt(String.valueOf(body.get("widthMm"))));
        }
        if (body.get("heightMm") != null) {
            cfg.setHeightMm(Integer.parseInt(String.valueOf(body.get("heightMm"))));
        }
        if (body.get("offsetXMm") != null) {
            cfg.setOffsetXMm(new BigDecimal(String.valueOf(body.get("offsetXMm"))));
        }
        if (body.get("offsetYMm") != null) {
            cfg.setOffsetYMm(new BigDecimal(String.valueOf(body.get("offsetYMm"))));
        }
        if (body.get("showCompanyHeader") != null) {
            cfg.setShowCompanyHeader(Boolean.parseBoolean(String.valueOf(body.get("showCompanyHeader"))));
        }
        cfg.setUpdatedBy(actor);
        return printerConfigRepository.save(cfg);
    }
}
