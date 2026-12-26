package com.unitech.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.unitech.store.entity.StockBalance;

import jakarta.persistence.LockModeType;

public interface StockBalanceRepository extends JpaRepository<StockBalance, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StockBalance s WHERE s.componentNumber = :comp AND s.plantNumber = :plant AND s.batchNumber = :batch")
    Optional<StockBalance> findForUpdate(
            @Param("comp") String componentNumber,
            @Param("plant") String plantNumber,
            @Param("batch") String batchNumber);

    Optional<StockBalance> findByComponentNumberAndPlantNumberAndBatchNumber(
            String componentNumber, String plantNumber, String batchNumber);

    List<StockBalance> findByComponentNumber(String componentNumber);

    List<StockBalance> findAllByOrderByComponentNumberAscPlantNumberAsc();
}
