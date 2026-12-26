package com.unitech.store;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.unitech.store.client.StoreIntegrationClient;
import com.unitech.store.client.StoreIntegrationClient.ComponentInfo;
import com.unitech.store.client.StoreIntegrationClient.OrderLineInfo;
import com.unitech.store.client.StoreIntegrationClient.ProductionOrderInfo;
import com.unitech.store.dto.MaterialIssueRequest;
import com.unitech.store.dto.MaterialReceiptRequest;
import com.unitech.store.dto.StockAdjustmentRequest;
import com.unitech.store.entity.MaterialIssue;
import com.unitech.store.entity.StockBalance;
import com.unitech.store.entity.StockTransaction;
import com.unitech.store.exception.ApiException;
import com.unitech.store.repository.MaterialIssueRepository;
import com.unitech.store.repository.StockBalanceRepository;
import com.unitech.store.repository.StockTransactionRepository;
import com.unitech.store.service.StoreService;

class StoreServiceTests {

    @Test
    void receiptIssueAndInsufficientStockProtection() {
        StockBalanceRepository balRepo = mock(StockBalanceRepository.class);
        StockTransactionRepository txnRepo = mock(StockTransactionRepository.class);
        MaterialIssueRepository issRepo = mock(MaterialIssueRepository.class);
        StoreIntegrationClient client = mock(StoreIntegrationClient.class);

        StoreService service = new StoreService(balRepo, txnRepo, issRepo, client);

        StockBalance balance = new StockBalance();
        balance.setComponentNumber("CMP-1");
        balance.setPlantNumber("1000");
        balance.setBatchNumber("");
        balance.setUnit("NOS");
        balance.setOnHandQty(BigDecimal.ZERO);

        when(client.getActiveComponent("CMP-1"))
                .thenReturn(new ComponentInfo(1L, "CMP-1", "Breaker", "NOS", true));
        when(balRepo.findForUpdate("CMP-1", "1000", "")).thenReturn(Optional.of(balance));
        when(balRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(txnRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, StockTransaction.class));
        when(issRepo.save(any())).thenAnswer(inv -> inv.getArgument(0, MaterialIssue.class));

        MaterialReceiptRequest rec = new MaterialReceiptRequest();
        rec.setComponentNumber("CMP-1");
        rec.setPlantNumber("1000");
        rec.setQuantity(new BigDecimal("10"));
        rec.setUnit("NOS");
        StockTransaction recTxn = service.receiveMaterial(rec, "store1");
        assertEquals("RECEIPT", recTxn.getTransactionType());
        assertEquals(new BigDecimal("10"), balance.getOnHandQty());

        when(client.getProductionOrder(1L)).thenReturn(new ProductionOrderInfo(
                1L, "PO-1", "PROD-1", "PNL-1", "1000", "BOM-1", "RELEASED",
                List.of(new OrderLineInfo(1L, "0010", "CMP-1", "Breaker", new BigDecimal("4"), BigDecimal.ZERO, "NOS"))));

        MaterialIssueRequest issReq = new MaterialIssueRequest();
        issReq.setProductionOrderId(1L);
        issReq.setComponentNumber("CMP-1");
        issReq.setPlantNumber("1000");
        issReq.setQuantity(new BigDecimal("4"));
        issReq.setUnit("NOS");

        MaterialIssue issued = service.issueToProduction(issReq, "store1");
        assertEquals("ISSUED", issued.getStatus());
        assertEquals(new BigDecimal("6"), balance.getOnHandQty());

        issReq.setQuantity(new BigDecimal("9"));
        ApiException ex = assertThrows(ApiException.class, () -> service.issueToProduction(issReq, "store1"));
        assertEquals("INSUFFICIENT_STOCK", ex.getCode());

        StockAdjustmentRequest adj = new StockAdjustmentRequest();
        adj.setComponentNumber("CMP-1");
        adj.setPlantNumber("1000");
        adj.setDeltaQuantity(new BigDecimal("-10"));
        adj.setUnit("NOS");
        adj.setReason("Correction");
        ApiException adjEx = assertThrows(ApiException.class, () -> service.adjustStock(adj, "manager"));
        assertEquals("INSUFFICIENT_STOCK", adjEx.getCode());
    }
}
