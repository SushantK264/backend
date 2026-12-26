
package com.unitech.masterdata.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.Bom;

public interface BomRepository extends JpaRepository<Bom, Long> {

    Optional<Bom> findByBomNumber(String bomNumber);

    List<Bom> findByPanelNumber(String panelNumber);

    boolean existsByBomNumber(String bomNumber);

    boolean existsByPanelNumberIgnoreCase(String panelNumber);
}
