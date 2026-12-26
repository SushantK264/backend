package com.unitech.store;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.unitech.store.client.StoreIntegrationClient;
import com.unitech.store.entity.StoreMaterialRequest;
import com.unitech.store.entity.StoreMaterialRequestItem;
import com.unitech.store.exception.ApiException;
import com.unitech.store.repository.StoreMaterialRequestRepository;
import com.unitech.store.service.StoreRequestService;

class StoreRequestServiceTests {

    @Test
    void storeShowsAndProcessesStrictlyOneRequestAtATimeInFifoOrder() {
        StoreMaterialRequestRepository repo = mock(StoreMaterialRequestRepository.class);
        StoreIntegrationClient client = mock(StoreIntegrationClient.class);
        StoreRequestService service = new StoreRequestService(repo, client);

        StoreMaterialRequest req1 = buildReq(1L, "REQ-001", "PNL-1", "WAITING_FOR_STORE", 10L);
        StoreMaterialRequest req2 = buildReq(2L, "REQ-002", "PNL-2", "WAITING_FOR_STORE", 20L);

        when(repo.findAllByOrderByRequestedAtAscIdAsc()).thenReturn(List.of(req1, req2));
        when(repo.findById(1L)).thenReturn(Optional.of(req1));
        when(repo.findById(2L)).thenReturn(Optional.of(req2));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0, StoreMaterialRequest.class));

        // While both are waiting, Store sees ONLY the oldest request (REQ-001)
        List<StoreMaterialRequest> activePending = service.getRequests("PENDING");
        assertEquals(1, activePending.size());
        assertEquals("REQ-001", activePending.get(0).getRequestNumber());

        // Attempting to pick or complete REQ-002 before REQ-001 finishes is blocked
        ApiException blocked = assertThrows(ApiException.class,
                () -> service.checkAllItems(2L, true, "store1"));
        assertEquals("STORE_QUEUE_BUSY", blocked.getCode());

        // Complete REQ-001
        service.checkAllItems(1L, true, "store1");
        StoreMaterialRequest completed = service.completeRequest(1L, "store1");
        assertEquals("MATERIAL_ISSUED", completed.getStatus());

        // Immediately after REQ-001 completes, REQ-002 automatically enters Store as the 1 active request
        List<StoreMaterialRequest> nextPending = service.getRequests("PENDING");
        assertEquals(1, nextPending.size());
        assertEquals("REQ-002", nextPending.get(0).getRequestNumber());

        // Trying to push a brand new REQ-003 while REQ-002 is still active at Store is blocked
        when(repo.findByProductionOrderId(3L)).thenReturn(Optional.empty());
        when(repo.findAllByOrderByRequestedAtAscIdAsc()).thenReturn(List.of(req1, req2));
        ApiException createBlocked = assertThrows(ApiException.class,
                () -> service.createRequest(3L, "Third batch", "prod1"));
        assertEquals("STORE_BUSY", createBlocked.getCode());
    }

    private StoreMaterialRequest buildReq(
            Long id, String reqNo, String panelNo, String status, Long itemId) {
        StoreMaterialRequest req = new StoreMaterialRequest();
        ReflectionTestUtils.setField(req, "id", id);
        req.setRequestNumber(reqNo);
        req.setProductionOrderId(id);
        req.setOrderNumber(reqNo);
        req.setPanelNumber(panelNo);
        req.setPlantNumber("1000");
        req.setBomId(id);
        req.setBomNumber("BOM-" + id);
        req.setStatus(status);
        req.setRequestedBy("prod1");
        ReflectionTestUtils.setField(req, "requestedAt", Instant.now());

        StoreMaterialRequestItem item = new StoreMaterialRequestItem();
        ReflectionTestUtils.setField(item, "id", itemId);
        item.setBomItemId(itemId);
        item.setItemNumber("0010");
        item.setComponentNumber("CP001");
        item.setDescription("Control Wire");
        item.setQuantity(BigDecimal.ONE);
        item.setUnit("NOS");
        item.setQrCodeId("CP001-" + id);
        req.addItem(item);
        return req;
    }
}
