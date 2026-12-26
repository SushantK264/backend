package com.unitech.production;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.unitech.production.client.ProductionIntegrationClient;
import com.unitech.production.client.ProductionIntegrationClient.QrLookupInfo;
import com.unitech.production.client.ProductionIntegrationClient.StoreOrderIssueSummary;
import com.unitech.production.dto.ScanComponentRequest;
import com.unitech.production.dto.StationAllocationRequest;
import com.unitech.production.entity.ComponentAssignment;
import com.unitech.production.entity.OrderStationStatus;
import com.unitech.production.entity.ProductionOrder;
import com.unitech.production.entity.ProductionOrderLine;
import com.unitech.production.entity.Station;
import com.unitech.production.exception.ApiException;
import com.unitech.production.repository.ComponentAssignmentRepository;
import com.unitech.production.repository.ProductionEventRepository;
import com.unitech.production.repository.ProductionOrderRepository;
import com.unitech.production.repository.StationRepository;
import com.unitech.production.service.ProductionEventService;
import com.unitech.production.service.ProductionService;

import tools.jackson.databind.ObjectMapper;

class ProductionServiceTests {

    @Test
    void enforcesStationAllocationWrongStationDuplicateAndStationCompletionGates() {
        ProductionOrderRepository orderRepo = mock(ProductionOrderRepository.class);
        ComponentAssignmentRepository assignRepo = mock(ComponentAssignmentRepository.class);
        ProductionEventRepository eventRepo = mock(ProductionEventRepository.class);
        ProductionEventService eventService = mock(ProductionEventService.class);
        ProductionIntegrationClient client = mock(ProductionIntegrationClient.class);
        StationRepository stationRepo = mock(StationRepository.class);

        ProductionService service = new ProductionService(
                orderRepo, assignRepo, eventRepo, eventService, client, stationRepo, new ObjectMapper());

        Station st1 = new Station();
        st1.setStationCode("ST-01");
        st1.setStationName("Station 1");
        st1.setSequenceOrder(1);
        st1.setActive(true);
        Station st2 = new Station();
        st2.setStationCode("ST-02");
        st2.setStationName("Station 2");
        st2.setSequenceOrder(2);
        st2.setActive(true);

        // Set IDs via reflection or order line match using Mockito answer/spy
        Station spySt1 = spy(st1);
        Station spySt2 = spy(st2);
        when(spySt1.getId()).thenReturn(1L);
        when(spySt2.getId()).thenReturn(2L);
        when(stationRepo.findByActiveTrueOrderBySequenceOrderAscIdAsc()).thenReturn(List.of(spySt1, spySt2));
        when(stationRepo.findById(1L)).thenReturn(Optional.of(spySt1));
        when(stationRepo.findById(2L)).thenReturn(Optional.of(spySt2));

        ProductionOrder order = spy(new ProductionOrder());
        when(order.getId()).thenReturn(1L);
        order.setOrderNumber("REQ-10");
        order.setPanelNumber("PNL-10");
        order.setPlantNumber("1000");
        order.setBomId(1L);
        order.setBomNumber("BOM-10");
        order.setStatus("MATERIAL_ISSUED");

        ProductionOrderLine line1 = spy(new ProductionOrderLine());
        when(line1.getId()).thenReturn(11L);
        line1.setBomItemId(101L);
        line1.setItemNumber("0010");
        line1.setComponentNumber("CP001");
        line1.setDescription("Wire");
        line1.setRequiredQty(new BigDecimal("1"));
        line1.setUnit("NOS");
        line1.setQrCodeId("CP001-0001");
        order.addLine(line1);

        when(orderRepo.findById(1L)).thenReturn(Optional.of(order));
        when(orderRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(orderRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assignRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, ComponentAssignment.class));

        // Premature completion blocked
        ApiException incEx = assertThrows(ApiException.class, () -> service.completeOrder(1L, "prod1"));
        assertEquals("PRODUCTION_INCOMPLETE", incEx.getCode());

        // Shared pool mode allows Station 1 or Station 2 directly; explicit allocation keeps wrong-station protection
        StationAllocationRequest allocReq = new StationAllocationRequest();
        StationAllocationRequest.ComponentAllocation ca = new StationAllocationRequest.ComponentAllocation();
        ca.setComponentNumber("CP001");
        ca.setStationId(1L);
        allocReq.setComponentAllocations(List.of(ca));
        service.allocateStations(1L, allocReq, "prod1");
        assertEquals(1L, line1.getAllocatedStationId());

        // Wrong BOM QR blocked
        when(client.lookupQrCode("CP001-OTHER")).thenReturn(new QrLookupInfo(
                200L, 2L, "BOM-OTHER", "PNL-X", "1000", null, "1.0", "ACTIVE",
                "0010", "CP001", "Wire", new BigDecimal("1"), "NOS", "CP001-OTHER"));
        ScanComponentRequest wrongBomReq = new ScanComponentRequest();
        wrongBomReq.setQrCodeId("CP001-OTHER");
        wrongBomReq.setStationId(1L);
        ApiException wrongEx = assertThrows(ApiException.class, () -> service.scanComponent(1L, wrongBomReq, "prod1"));
        assertEquals("QR_WRONG_BOM", wrongEx.getCode());

        // Valid QR at WRONG station (Station 2 instead of Station 1) blocked!
        when(client.lookupQrCode("CP001-0001")).thenReturn(new QrLookupInfo(
                101L, 1L, "BOM-10", "PNL-10", "1000", null, "1.0", "ACTIVE",
                "0010", "CP001", "Wire", new BigDecimal("1"), "NOS", "CP001-0001"));
        when(client.getOrderIssues(1L)).thenReturn(new StoreOrderIssueSummary(
                Map.of("CP001", new BigDecimal("1")), Map.of("CP001", "ISS-1")));

        ScanComponentRequest wrongStationReq = new ScanComponentRequest();
        wrongStationReq.setQrCodeId("CP001-0001");
        wrongStationReq.setStationId(2L);
        ApiException wrongStEx = assertThrows(ApiException.class,
                () -> service.scanComponent(1L, wrongStationReq, "prod1"));
        assertEquals("WRONG_STATION", wrongStEx.getCode());

        // Valid QR at allocated Station 1 succeeds & moves order to ASSEMBLY_IN_PROGRESS
        ScanComponentRequest validReq = new ScanComponentRequest();
        validReq.setQrCodeId("CP001-0001");
        validReq.setStationId(1L);
        validReq.setMethod("MANUAL_ENTRY");
        ComponentAssignment asgn = service.scanComponent(1L, validReq, "prod1");
        assertEquals("MANUAL_ENTRY", asgn.getConsumptionMethod());
        assertEquals("Station 1", asgn.getStationName());
        assertTrue(line1.isAssigned());
        assertEquals("ASSEMBLY_IN_PROGRESS", order.getStatus());

        // Duplicate scan blocked
        ApiException dupEx = assertThrows(ApiException.class, () -> service.scanComponent(1L, validReq, "prod1"));
        assertEquals("QR_ALREADY_ASSIGNED", dupEx.getCode());

        // Cannot submit to Quality before completing Station 1
        ApiException stNotDone = assertThrows(ApiException.class, () -> service.completeOrder(1L, "prod1"));
        assertEquals("STATION_NOT_COMPLETED", stNotDone.getCode());

        // Complete Station 1 -> STATION_COMPLETED
        service.completeStation(1L, 1L, "prod1");
        OrderStationStatus stStatus = order.getStationStatuses().get(0);
        assertEquals("STATION_COMPLETED", stStatus.getStatus());

        // Final Submit to Quality -> WAITING_FOR_QUALITY
        ProductionOrder completed = service.completeOrder(1L, "prod1");
        assertEquals("WAITING_FOR_QUALITY", completed.getStatus());
    }

    @Test
    void allowsSharedPoolScanningAcrossStationsAndDirectSubmitToQualityWhenAllPartsDone() {
        ProductionOrderRepository orderRepo = mock(ProductionOrderRepository.class);
        ComponentAssignmentRepository assignRepo = mock(ComponentAssignmentRepository.class);
        ProductionEventRepository eventRepo = mock(ProductionEventRepository.class);
        ProductionEventService eventService = mock(ProductionEventService.class);
        ProductionIntegrationClient client = mock(ProductionIntegrationClient.class);
        StationRepository stationRepo = mock(StationRepository.class);

        ProductionService service = new ProductionService(
                orderRepo, assignRepo, eventRepo, eventService, client, stationRepo, new ObjectMapper());

        Station spySt1 = spy(new Station());
        spySt1.setStationCode("ST-01");
        spySt1.setStationName("Station 1");
        when(spySt1.getId()).thenReturn(1L);
        Station spySt2 = spy(new Station());
        spySt2.setStationCode("ST-02");
        spySt2.setStationName("Station 2");
        when(spySt2.getId()).thenReturn(2L);
        when(stationRepo.findById(1L)).thenReturn(Optional.of(spySt1));
        when(stationRepo.findById(2L)).thenReturn(Optional.of(spySt2));

        ProductionOrder order = spy(new ProductionOrder());
        when(order.getId()).thenReturn(2L);
        order.setOrderNumber("REQ-POOL");
        order.setPanelNumber("PNL-POOL");
        order.setPlantNumber("1000");
        order.setBomId(2L);
        order.setBomNumber("BOM-POOL");
        order.setStatus("MATERIAL_ISSUED");

        ProductionOrderLine l1 = spy(new ProductionOrderLine());
        when(l1.getId()).thenReturn(21L);
        l1.setBomItemId(201L);
        l1.setItemNumber("0010");
        l1.setComponentNumber("CP001");
        l1.setDescription("Wire Batch");
        l1.setRequiredQty(new BigDecimal("5"));
        l1.setUnit("NOS");
        l1.setQrCodeId("CP001-0001");
        l1.setBatchQr(true);
        ProductionOrderLine l2 = spy(new ProductionOrderLine());
        when(l2.getId()).thenReturn(22L);
        l2.setBomItemId(202L);
        l2.setItemNumber("0020");
        l2.setComponentNumber("MCB01");
        l2.setDescription("Breaker");
        l2.setRequiredQty(new BigDecimal("1"));
        l2.setUnit("NOS");
        l2.setQrCodeId("MCB01-0001");
        order.addLine(l1);
        order.addLine(l2);

        when(orderRepo.findById(2L)).thenReturn(Optional.of(order));
        when(orderRepo.findByIdForUpdate(2L)).thenReturn(Optional.of(order));
        when(orderRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assignRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, ComponentAssignment.class));
        when(client.lookupQrCode("CP001-0001")).thenReturn(new QrLookupInfo(
                201L, 2L, "BOM-POOL", "PNL-POOL", "1000", null, "1.0", "ACTIVE",
                "0010", "CP001", "Wire Batch", new BigDecimal("5"), "NOS", "CP001-0001"));
        when(client.lookupQrCode("MCB01-0001")).thenReturn(new QrLookupInfo(
                202L, 2L, "BOM-POOL", "PNL-POOL", "1000", null, "1.0", "ACTIVE",
                "0020", "MCB01", "Breaker", new BigDecimal("1"), "NOS", "MCB01-0001"));
        when(client.getOrderIssues(2L)).thenReturn(new StoreOrderIssueSummary(
                Map.of("CP001", new BigDecimal("5"), "MCB01", new BigDecimal("1")),
                Map.of("CP001", "ISS-1", "MCB01", "ISS-1")));

        // Station 1 consumes CP001-0001 directly from MATERIAL_ISSUED
        ScanComponentRequest s1 = new ScanComponentRequest();
        s1.setQrCodeId("CP001-0001");
        s1.setStationId(1L);
        ComponentAssignment a1 = service.scanComponent(2L, s1, "prod1");
        assertEquals("Station 1", a1.getStationName());
        assertEquals("ASSEMBLY_IN_PROGRESS", order.getStatus());

        // Station 2 sees & consumes remaining MCB01-0001 directly
        ScanComponentRequest s2 = new ScanComponentRequest();
        s2.setQrCodeId("MCB01-0001");
        s2.setStationId(2L);
        ComponentAssignment a2 = service.scanComponent(2L, s2, "prod1");
        assertEquals("Station 2", a2.getStationName());

        // All parts consumed across stations -> ready to submit to Quality directly
        ProductionOrder done = service.completeOrder(2L, "prod1");
        assertEquals("WAITING_FOR_QUALITY", done.getStatus());
    }

    @Test
    void blocksSendingSecondRequestWhileOneIsAlreadyActiveAtStore() {
        ProductionOrderRepository orderRepo = mock(ProductionOrderRepository.class);
        ComponentAssignmentRepository assignRepo = mock(ComponentAssignmentRepository.class);
        ProductionEventRepository eventRepo = mock(ProductionEventRepository.class);
        ProductionEventService eventService = mock(ProductionEventService.class);
        ProductionIntegrationClient client = mock(ProductionIntegrationClient.class);
        StationRepository stationRepo = mock(StationRepository.class);

        ProductionService service = new ProductionService(
                orderRepo, assignRepo, eventRepo, eventService, client, stationRepo, new ObjectMapper());

        ProductionOrder active = spy(new ProductionOrder());
        when(active.getId()).thenReturn(1L);
        active.setOrderNumber("REQ-ACTIVE");
        active.setPanelNumber("PNL-ACTIVE");
        active.setStatus("WAITING_FOR_STORE");

        ProductionOrder draft = spy(new ProductionOrder());
        when(draft.getId()).thenReturn(2L);
        draft.setOrderNumber("REQ-NEXT");
        draft.setPanelNumber("PNL-NEXT");
        draft.setStatus("BOM_UPLOADED");

        when(orderRepo.findById(2L)).thenReturn(Optional.of(draft));
        when(orderRepo.findByStatusInOrderByCreatedAtAscIdAsc(any())).thenReturn(List.of(active));
        when(orderRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        ApiException blocked = assertThrows(ApiException.class,
                () -> service.sendToStore(2L, "Next batch", "prod1"));
        assertEquals("STORE_BUSY", blocked.getCode());

        // Once Store completes and returns active request, queue clears and next send succeeds
        when(orderRepo.findByStatusInOrderByCreatedAtAscIdAsc(any())).thenReturn(List.of());
        ProductionOrder sent = service.sendToStore(2L, "Next batch", "prod1");
        assertEquals("WAITING_FOR_STORE", sent.getStatus());
    }
}
