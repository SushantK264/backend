package com.unitech.store.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.store.entity.StockTransaction;

public interface StockTransactionRepository extends JpaRepository<StockTransaction, Long> {

    Optional<StockTransaction> findByIdempotencyKey(String idempotencyKey);

    List<StockTransaction> findAllByOrderByOccurredAtDesc();

    List<StockTransaction> findByComponentNumberOrderByOccurredAtDesc(String componentNumber);

    List<StockTransaction> findByTransactionTypeOrderByOccurredAtDesc(String transactionType);
}
