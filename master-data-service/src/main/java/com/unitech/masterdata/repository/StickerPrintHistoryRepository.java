package com.unitech.masterdata.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.StickerPrintHistory;

public interface StickerPrintHistoryRepository extends JpaRepository<StickerPrintHistory, Long> {

    List<StickerPrintHistory> findByBomIdOrderByPrintedAtDesc(Long bomId);

    List<StickerPrintHistory> findByQrCodeIdOrderByPrintedAtDesc(String qrCodeId);

    long countByQrCodeId(String qrCodeId);
}
