package com.unitech.production.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.production.entity.Station;

public interface StationRepository extends JpaRepository<Station, Long> {
    List<Station> findAllByOrderBySequenceOrderAscIdAsc();
    List<Station> findByActiveTrueOrderBySequenceOrderAscIdAsc();
    boolean existsByStationCodeIgnoreCase(String stationCode);
    boolean existsByStationNameIgnoreCase(String stationName);
}
