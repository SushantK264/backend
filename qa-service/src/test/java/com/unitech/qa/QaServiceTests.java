package com.unitech.qa;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.unitech.qa.client.QaIntegrationClient;
import com.unitech.qa.client.QaIntegrationClient.ProductionOrderInfo;
import com.unitech.qa.dto.InspectionRequest;
import com.unitech.qa.dto.InspectionRequest.NonConformanceInput;
import com.unitech.qa.entity.NonConformance;
import com.unitech.qa.entity.QaInspection;
import com.unitech.qa.exception.ApiException;
import com.unitech.qa.repository.NonConformanceRepository;
import com.unitech.qa.repository.QaInspectionRepository;
import com.unitech.qa.service.QaService;

class QaServiceTests {

    @Test
    void failCreatesNcrAndReinspectionAppendsAttemptWithoutOverwriting() {
        QaInspectionRepository inspRepo = mock(QaInspectionRepository.class);
        NonConformanceRepository ncrRepo = mock(NonConformanceRepository.class);
        QaIntegrationClient client = mock(QaIntegrationClient.class);

        QaService service = new QaService(inspRepo, ncrRepo, client);

        List<QaInspection> savedList = new ArrayList<>();
        when(client.getOrder(1L)).thenReturn(new ProductionOrderInfo(
                1L, "PO-1", "PROD-1", "PNL-1", "1000", "BOM-1", "QA_PENDING"));
        when(inspRepo.findByProductionOrderIdOrderByAttemptNumberAsc(1L)).thenAnswer(inv -> List.copyOf(savedList));
        when(inspRepo.save(any())).thenAnswer(inv -> {
            QaInspection q = inv.getArgument(0);
            savedList.add(q);
            return q;
        });
        when(ncrRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, NonConformance.class));

        InspectionRequest failReq = new InspectionRequest();
        failReq.setProductionOrderId(1L);
        failReq.setResult("FAIL");
        NonConformanceInput ncr = new NonConformanceInput();
        ncr.setDefectCode("TORQUE_LOW");
        ncr.setDescription("Breaker lug loose");
        ncr.setSeverity("MAJOR");
        ncr.setDisposition("REWORK");
        failReq.setNonConformance(ncr);

        Map<String, Object> res1 = service.recordInspection(failReq, "qa1");
        QaInspection q1 = (QaInspection) res1.get("inspection");
        assertEquals(1, q1.getAttemptNumber());
        assertEquals("FAIL", q1.getResult());
        assertNotNull(res1.get("nonConformance"));
        verify(client).updateOrderQaStatus(eq(1L), eq("QA_FAIL"), any());

        when(inspRepo.findById(any())).thenReturn(Optional.of(q1));
        when(client.getOrder(1L)).thenReturn(new ProductionOrderInfo(
                1L, "PO-1", "PROD-1", "PNL-1", "1000", "BOM-1", "REWORK"));

        InspectionRequest passReq = new InspectionRequest();
        passReq.setProductionOrderId(1L);
        passReq.setResult("PASS");
        passReq.setRemarks("Torque corrected");

        Map<String, Object> res2 = service.reinspect(10L, passReq, "qa1");
        QaInspection q2 = (QaInspection) res2.get("inspection");
        assertEquals(2, q2.getAttemptNumber());
        assertEquals("PASS", q2.getResult());
        assertEquals(2, savedList.size());
    }

    @Test
    void statefulChecklistBlocksApprovalWhenIncompleteOrFailed() {
        QaInspectionRepository inspRepo = mock(QaInspectionRepository.class);
        NonConformanceRepository ncrRepo = mock(NonConformanceRepository.class);
        QaIntegrationClient client = mock(QaIntegrationClient.class);

        QaService service = new QaService(inspRepo, ncrRepo, client);
        QaIntegrationClient.OrderLineInfo line1 = new QaIntegrationClient.OrderLineInfo(
                10L, 100L, "0010", "CP001", "Wire", java.math.BigDecimal.ONE, "NOS",
                "CP001-0001", true, "Station 1", "prod1", java.time.Instant.now());

        when(client.getOrder(5L)).thenReturn(new ProductionOrderInfo(
                5L, "REQ-5", "PROD-5", "PN-5", "1000", "BOM-5", "WAITING_FOR_QUALITY", List.of(line1)));
        when(inspRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, QaInspection.class));

        QaInspection started = service.startOrResumeInspection(5L, "qa1");
        assertEquals("IN_PROGRESS", started.getStatus());
        assertEquals(1, started.getItems().size());
        assertEquals("PENDING", started.getItems().get(0).getResult());

        when(inspRepo.findById(any())).thenReturn(Optional.of(started));
        assertThrows(ApiException.class, () -> service.submitFinalApproval(1L, "ok", "qa1"));

        service.verifyAllItems(1L, true, "qa1");
        assertEquals("VERIFIED", started.getItems().get(0).getResult());

        QaInspection approved = service.submitFinalApproval(1L, "All verified", "qa1");
        assertEquals("PASS", approved.getResult());
        verify(client).updateOrderQaStatus(eq(5L), eq("APPROVED"), any());
    }
}
