package com.unitech.traceability.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.traceability.entity.GenealogyLink;

public interface GenealogyLinkRepository extends JpaRepository<GenealogyLink, Long> {
    boolean existsByQrCodeId(String qrCodeId);
}
