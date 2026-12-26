package com.unitech.masterdata.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.StationComponentRequirement;

public interface StationComponentRequirementRepository extends JpaRepository<StationComponentRequirement, Long> {
    List<StationComponentRequirement> findByProductNumberIgnoreCaseOrderBySequenceNoAscStationIdAscComponentNumberAsc(String productNumber);
    List<StationComponentRequirement> findAllByOrderByProductNumberAscSequenceNoAscStationIdAsc();
}
