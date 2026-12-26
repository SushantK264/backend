package com.unitech.masterdata;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.util.Optional;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.unitech.masterdata.dto.BomPreviewResponse;
import com.unitech.masterdata.dto.BomResponse;
import com.unitech.masterdata.dto.BomUploadRequest;
import com.unitech.masterdata.entity.Bom;
import com.unitech.masterdata.entity.Component;
import com.unitech.masterdata.entity.ComponentSequence;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.BomItemRepository;
import com.unitech.masterdata.repository.BomRepository;
import com.unitech.masterdata.repository.ComponentRepository;
import com.unitech.masterdata.repository.ComponentSequenceRepository;
import com.unitech.masterdata.repository.ProductRepository;
import com.unitech.masterdata.service.BomService;
import com.unitech.masterdata.service.MasterAuditService;
import com.unitech.masterdata.util.ExcelUtil;
import com.unitech.masterdata.util.QRCodeUtil;

class BomServiceTests {

    private BomService createService(
            BomRepository bomRepo,
            BomItemRepository itemRepo,
            ComponentRepository compRepo,
            ComponentSequenceRepository seqRepo) {
        return new BomService(
                bomRepo,
                itemRepo,
                compRepo,
                mock(ProductRepository.class),
                new ExcelUtil(),
                new QRCodeUtil(),
                mock(MasterAuditService.class),
                null,
                seqRepo);
    }

    private MockMultipartFile buildExcel(String filename, String[][] data) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("BOM");
            for (int r = 0; r < data.length; r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < data[r].length; c++) {
                    row.createCell(c).setCellValue(data[r][c]);
                }
            }
            wb.write(out);
            return new MockMultipartFile("file", filename,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }

    @Test
    void serializesEveryPhysicalChildPartWithGlobalUniqueSequenceIds() throws Exception {
        BomRepository bomRepo = mock(BomRepository.class);
        BomItemRepository itemRepo = mock(BomItemRepository.class);
        ComponentRepository compRepo = mock(ComponentRepository.class);
        ComponentSequenceRepository seqRepo = mock(ComponentSequenceRepository.class);

        when(bomRepo.existsByBomNumber(any())).thenReturn(false);
        when(itemRepo.existsByQrCodeId(any())).thenReturn(false);
        when(compRepo.findByComponentNumber(any())).thenReturn(Optional.empty());
        when(compRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, Component.class));
        when(seqRepo.findForUpdate("CP001"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new ComponentSequence("CP001", 2L)));
        when(seqRepo.findForUpdate("RL002")).thenReturn(Optional.empty());
        when(bomRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, Bom.class));

        BomService service = createService(bomRepo, itemRepo, compRepo, seqRepo);

        MockMultipartFile file1 = buildExcel("bom.xlsx", new String[][]{
                {"Panel Number", "Component ID", "Component Description", "Required Quantity", "Unit"},
                {"PN001", "CP001", "Wire", "5", "NOS"},
                {"PN001", "RL002", "Relay 24V", "1", "NOS"}
        });

        BomUploadRequest req1 = new BomUploadRequest();
        req1.setBomNumber("BOM-100");
        req1.setRevision("1.0");

        BomPreviewResponse preview = service.previewBom(req1, file1);
        assertTrue(preview.isValid());
        assertEquals("PN001", preview.getPanelNumber());

        // Default: 1 QR per BOM line (e.g. 30 child parts in BOM -> 30 default QRs)
        BomResponse resp = service.uploadBom(req1, file1, "prod1");
        assertEquals("PN001", resp.getPanelNumber());
        assertEquals(2, resp.getItems().size());
        assertEquals("CP001-0001", resp.getItems().get(0).getQrCodeId());
        assertEquals(new java.math.BigDecimal("5"), resp.getItems().get(0).getQuantity());
        assertFalse(resp.getItems().get(0).isBatchQr());
        assertEquals("RL002-0001", resp.getItems().get(1).getQrCodeId());
        assertNotNull(resp.getItems().get(0).getQrCodeBase64());
        assertFalse(service.generateQrImage("CP001-0001").isBlank());

        MockMultipartFile file2 = buildExcel("bom2.xlsx", new String[][]{
                {"Panel Number", "Component ID", "Component Description", "Required Quantity", "Unit"},
                {"PN002", "CP001", "Wire", "2", "NOS"}
        });
        BomUploadRequest req2 = new BomUploadRequest();
        req2.setBomNumber("BOM-101");
        BomResponse resp2 = service.uploadBom(req2, file2, "prod1");
        assertEquals(1, resp2.getItems().size());
        assertEquals("CP001-0002", resp2.getItems().get(0).getQrCodeId());
    }

    @Test
    void rejectsNonXlsxDuplicateComponentsInvalidRowsAndUnknownQr() throws Exception {
        BomRepository bomRepo = mock(BomRepository.class);
        BomItemRepository itemRepo = mock(BomItemRepository.class);
        ComponentRepository compRepo = mock(ComponentRepository.class);
        BomService service = createService(bomRepo, itemRepo, compRepo, null);

        BomUploadRequest req = new BomUploadRequest();
        req.setBomNumber("BOM-DUP");
        req.setPanelNumber("PNL-1");

        MockMultipartFile dupCompFile = buildExcel("bom.xlsx", new String[][]{
                {"Panel Number", "Component ID", "Component Description", "Required Quantity", "Unit"},
                {"PNL-1", "CP001", "Wire", "2", "NOS"},
                {"PNL-1", "CP001", "Duplicate Wire", "0", ""}
        });

        BomPreviewResponse badPreview = service.previewBom(req, dupCompFile);
        assertFalse(badPreview.isValid());
        assertTrue(badPreview.getErrors().size() >= 3);
        assertTrue(badPreview.getErrors().stream().anyMatch(e -> "DUPLICATE_COMPONENT".equals(e.code())));

        when(bomRepo.existsByBomNumber("BOM-BAD")).thenReturn(false);
        req.setBomNumber("BOM-BAD");
        MockMultipartFile xlsFile = new MockMultipartFile("file", "bom.xls", "application/vnd.ms-excel", "hello".getBytes());
        ApiException extEx = assertThrows(ApiException.class, () -> service.uploadBom(req, xlsFile, "prod1"));
        assertEquals("VALIDATION_ERROR", extEx.getCode());

        when(itemRepo.findByQrCodeId("CP001-9999")).thenReturn(Optional.empty());
        ApiException qrEx = assertThrows(ApiException.class, () -> service.getBomItemByQrCodeId("CP001-9999"));
        assertEquals("QR_NOT_FOUND", qrEx.getCode());
    }

    @Test
    void togglesBatchSameQrAndSeparateUniqueQrBeforeStoreSubmission() throws Exception {
        BomRepository bomRepo = mock(BomRepository.class);
        BomItemRepository itemRepo = mock(BomItemRepository.class);
        ComponentRepository compRepo = mock(ComponentRepository.class);
        ComponentSequenceRepository seqRepo = mock(ComponentSequenceRepository.class);

        when(bomRepo.existsByBomNumber(any())).thenReturn(false);
        when(itemRepo.existsByQrCodeId(any())).thenReturn(false);
        when(compRepo.findByComponentNumber(any())).thenReturn(Optional.empty());
        when(compRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, Component.class));
        when(seqRepo.findForUpdate("CP001")).thenReturn(Optional.empty());
        java.util.List<Bom> savedHolder = new java.util.ArrayList<>();
        when(bomRepo.save(any())).thenAnswer(inv -> {
            Bom b = inv.getArgument(0, Bom.class);
            if (savedHolder.isEmpty()) savedHolder.add(b);
            else savedHolder.set(0, b);
            return b;
        });

        BomService service = createService(bomRepo, itemRepo, compRepo, seqRepo);
        MockMultipartFile file = buildExcel("bom.xlsx", new String[][]{
                {"Panel Number", "Component ID", "Component Description", "Required Quantity", "Unit"},
                {"PN010", "CP001", "Wire", "3", "NOS"}
        });
        BomUploadRequest req = new BomUploadRequest();
        req.setBomNumber("BOM-BATCH-1");
        BomResponse initial = service.uploadBom(req, file, "prod1");
        assertEquals(1, initial.getItems().size());
        assertFalse(initial.getItems().get(0).isBatchQr());
        assertEquals("CP001-0001", initial.getItems().get(0).getQrCodeId());

        Bom savedEntity = savedHolder.get(0);
        when(bomRepo.findById(any())).thenReturn(Optional.of(savedEntity));

        BomResponse batched = service.configureQrModes(1L,
                java.util.Map.of("modes", java.util.List.of(java.util.Map.of("componentNumber", "CP001", "batchQr", true))),
                "prod1");
        assertEquals(1, batched.getItems().size());
        assertTrue(batched.getItems().get(0).isBatchQr());
        assertEquals(new java.math.BigDecimal("3"), batched.getItems().get(0).getQuantity());
        assertEquals("CP001-0001", batched.getItems().get(0).getQrCodeId());

        BomResponse unbatched = service.configureQrModes(1L,
                java.util.Map.of("modes", java.util.List.of(java.util.Map.of("componentNumber", "CP001", "batchQr", false))),
                "prod1");
        assertEquals(1, unbatched.getItems().size());
        assertFalse(unbatched.getItems().get(0).isBatchQr());
        assertEquals("CP001-0001", unbatched.getItems().get(0).getQrCodeId());
    }
}
