package com.unitech.store.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record StockBalanceResponse(
        Long id,
        String componentNumber,
        String componentDescription,
        String plantNumber,
        String storageLocation,
        String batchNumber,
        String unit,
        BigDecimal onHandQty,
        BigDecimal reservedQty,
        BigDecimal availableQty,
        BigDecimal minStockQty,
        boolean lowStock,
        Instant updatedAt) {}
