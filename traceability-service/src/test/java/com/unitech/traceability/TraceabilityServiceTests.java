package com.unitech.traceability;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.unitech.traceability.client.TraceabilityIntegrationClient;
import com.unitech.traceability.client.TraceabilityIntegrationClient.ComponentAssignmentInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.OrderLineInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.ProductionOrderInfo;
import com.unitech.traceability.client.TraceabilityIntegrationClient.QaInspectionInfo;
import com.unitech.traceability.dto.CreateFinishedProductRequest;
import com.unitech.traceability.dto.DeliveryRequest;
import com.unitech.traceability.dto.ReplacementRequest;
import com.unitech.traceability.entity.FinishedProduct;
import com.unitech.traceability.entity.GenealogyLink;
import com.unitech.traceability.exception.ApiException;
import com.unitech.traceability.repository.ComponentReplacementRepository;
import com.unitech.traceability.repository.EnterpriseAuditEventRepository;
import com.unitech.traceability.repository.FinishedProductRepository;
import com.unitech.traceability.repository.GenealogyLinkRepository;
import com.unitech.traceability.repository.TraceabilityLookupLogRepository;
import com.unitech.traceability.service.TraceabilityService;
import com.unitech.traceability.util.QRCodeUtil;
import com.unitech.traceability.util.TraceabilityExcelGenerator;
import com.unitech.traceability.util.TraceabilityPdfGenerator;

class TraceabilityServiceTests {

    @Test
    void qaGateDeliveryAndAfterDeliveryReplacementPreserveOriginalHistory() {
        FinishedProductRepository prodRepo = mock(FinishedProductRepository.class);
        TraceabilityLookupLogRepository logRepo = mock(TraceabilityLookupLogRepository.class);
        TraceabilityIntegrationClient client = mock(TraceabilityIntegrationClient.class);
        GenealogyLinkRepository linkRepo = mock(GenealogyLinkRepository.class);
        ComponentReplacementRepository replRepo = mock(ComponentReplacementRepository.class);
        EnterpriseAuditEventRepository auditRepo = mock(EnterpriseAuditEventRepository.class);
        QRCodeUtil qrUtil = new QRCodeUtil();
        TraceabilityPdfGenerator pdfGen = new TraceabilityPdfGenerator(qrUtil, "Asia/Kolkata");
        TraceabilityExcelGenerator excelGen = new TraceabilityExcelGenerator("Asia/Kolkata");

        TraceabilityService service = new TraceabilityService(
                prodRepo, logRepo, client, qrUtil, pdfGen, excelGen, linkRepo, replRepo, auditRepo);

        ProductionOrderInfo pendingOrder = new ProductionOrderInfo(
                1L, "REQ-1", "PROD-1", "PNL-1", "1000", 10L, "BOM-1", "1.0",
                "WAITING_FOR_QUALITY", "prod1", Instant.now(), Instant.now(), "prod1",
                List.of(new OrderLineInfo(1L, 100L, "0010", "CP001", "Wire",
                        new BigDecimal("1"), new BigDecimal("1"), "NOS", "CP001-0001", true)));

        when(prodRepo.findByProductionOrderId(1L)).thenReturn(Optional.empty());
        when(client.getOrder(1L)).thenReturn(pendingOrder);
        when(client.getOrderInspections(1L)).thenReturn(List.of());

        CreateFinishedProductRequest req = new CreateFinishedProductRequest();
        req.setProductionOrderId(1L);

        ApiException gateEx = assertThrows(ApiException.class, () -> service.createFinishedProduct(req, "qa1"));
        assertEquals("QA_NOT_PASSED", gateEx.getCode());

        ProductionOrderInfo passedOrder = new ProductionOrderInfo(
                1L, "REQ-1", "PROD-1", "PNL-1", "1000", 10L, "BOM-1", "1.0",
                "APPROVED", "prod1", Instant.now(), Instant.now(), "prod1",
                pendingOrder.lines());
        when(client.getOrder(1L)).thenReturn(passedOrder);
        when(client.getOrderInspections(1L)).thenReturn(List.of(
                new QaInspectionInfo(5L, "QA-001", 1L, 1, "PASS", "PASS", "RELEASE", "qa1", Instant.now(), "OK")));
        when(client.getOrderComponents(1L)).thenReturn(List.of(
                new ComponentAssignmentInfo(9L, 1L, 100L, "0010", "CP001-0001", "CP001",
                        "Wire", new BigDecimal("1"), "NOS", "REQ-1", "Station 1", "QR_SCAN", "prod1", Instant.now(), "ASSIGNED")));
        when(client.getOrderEvents(1L)).thenReturn(List.of());
        when(client.getOrderStoreIssues(1L)).thenReturn(List.of());
        when(prodRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, FinishedProduct.class));

        Map<String, Object> created = service.createFinishedProduct(req, "qa1");
        assertTrue(String.valueOf(created.get("productUid")).matches("PROD-1-\\d{4}-00001"));
        String mainQrId = String.valueOf(created.get("mainQrId"));
        assertTrue(mainQrId.startsWith("UT-FP-"));
        assertNotNull(created.get("mainQrBase64"));
        String qrUrl = String.valueOf(created.get("finalQrText"));
        assertTrue(qrUrl.endsWith("/api/traceability/public/qr/" + mainQrId + "/report.pdf"));

        // Delivery + Replacement lifecycle preserving original genealogy link
        FinishedProduct sampleFp = buildSampleProduct();
        when(prodRepo.findByProductUid("SN-20261224-TEST")).thenReturn(Optional.of(sampleFp));
        when(prodRepo.findByMainQrId("UT-FP-TEST0001")).thenReturn(Optional.of(sampleFp));
        when(linkRepo.existsByQrCodeId("CP001-0001")).thenReturn(true);
        when(linkRepo.existsByQrCodeId("CP001-SPARE99")).thenReturn(false);
        when(replRepo.existsByReplacementChildPartId("CP001-SPARE99")).thenReturn(false);

        DeliveryRequest delReq = new DeliveryRequest();
        delReq.setCustomerName("ACME Power");
        delReq.setDeliveryReferenceNumber("INV-2026-99");
        Map<String, Object> delivered = service.recordDelivery("SN-20261224-TEST", delReq, "qa1");
        assertEquals("DELIVERED", delivered.get("deliveryStatus"));
        String deliveredQrUrl = String.valueOf(delivered.get("finalQrText"));
        assertTrue(deliveredQrUrl.endsWith("/api/traceability/public/qr/UT-FP-TEST0001/report.pdf"));

        // Verify direct unauthenticated QR PDF report generation & download metadata
        TraceabilityService.PublicPdfReport publicPdf = service.generatePublicPdfByQrId(deliveredQrUrl);
        assertEquals("Traceability-SN-20261224-TEST.pdf", publicPdf.filename());
        assertTrue(new String(publicPdf.pdfBytes(), 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        // Verify smart lookup works identically via QR PDF URL OR fallback Product Number
        Map<String, Object> viaQrUrl = service.lookupSmart(deliveredQrUrl, "admin");
        Map<String, Object> viaProductNumber = service.lookupSmart("SN-20261224-TEST", "admin");
        assertEquals("SN-20261224-TEST", viaQrUrl.get("productUid"));
        assertEquals("SN-20261224-TEST", viaProductNumber.get("productUid"));
        assertEquals("ACME Power", viaProductNumber.get("customerName"));

        ReplacementRequest replReq = new ReplacementRequest();
        replReq.setOriginalChildPartId("CP001-0001");
        replReq.setReplacementChildPartId("CP001-SPARE99");
        replReq.setReplacementReason("Relay coil burnt during field test");
        replReq.setServiceReference("SRV-77");
        Map<String, Object> replaced = service.recordReplacement("SN-20261224-TEST", replReq, "qa1");
        assertEquals(true, replaced.get("hasReplacement"));
        assertEquals(1, sampleFp.getGenealogyLinks().size());
        assertEquals("CP001-0001", sampleFp.getGenealogyLinks().get(0).getQrCodeId());
        assertEquals("REPLACED", sampleFp.getGenealogyLinks().get(0).getLifecycleStatus());
        assertEquals(1, sampleFp.getReplacements().size());
        assertEquals("CP001-SPARE99", sampleFp.getReplacements().get(0).getReplacementChildPartId());

        byte[] pdfBytes = pdfGen.generatePdf(sampleFp, List.of());
        assertTrue(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));
    }

    private FinishedProduct buildSampleProduct() {
        FinishedProduct fp = new FinishedProduct();
        fp.setProductUid("SN-20261224-TEST");
        fp.setPanelNumber("PNL-1");
        fp.setPlantNumber("1000");
        fp.setProductionOrderId(1L);
        fp.setProductionOrderNumber("REQ-1");
        fp.setBomId(10L);
        fp.setBomNumber("BOM-1");
        fp.setBomRevision("1.0");
        fp.setMainQrId("UT-FP-TEST0001");
        fp.setQaStatus("PASS");
        fp.setReleasedBy("qa1");
        GenealogyLink link = spy(new GenealogyLink());
        when(link.getId()).thenReturn(42L);
        link.setBomItemRef(100L);
        link.setItemNumber("0010");
        link.setComponentNumber("CP001");
        link.setComponentDescription("Wire");
        link.setQrCodeId("CP001-0001");
        link.setRequiredQty(BigDecimal.ONE);
        link.setAssignedQty(BigDecimal.ONE);
        link.setUnit("NOS");
        fp.addGenealogyLink(link);
        return fp;
    }
}
