
package com.unitech.masterdata.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.BomItem;

public interface BomItemRepository extends JpaRepository<BomItem, Long> {

    List<BomItem> findByBomId(Long bomId);

    Optional<BomItem> findByQrCodeId(String qrCodeId);

    boolean existsByQrCodeId(String qrCodeId);
}
