package com.unitech.production.service;

import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.unitech.production.dto.StationRequest;
import com.unitech.production.entity.Station;
import com.unitech.production.exception.ApiException;
import com.unitech.production.repository.ComponentAssignmentRepository;
import com.unitech.production.repository.StationRepository;

@Service
public class StationService {

    private final StationRepository stationRepository;
    private final ComponentAssignmentRepository assignmentRepository;

    public StationService(StationRepository stationRepository) {
        this(stationRepository, null);
    }

    @Autowired
    public StationService(StationRepository stationRepository, ComponentAssignmentRepository assignmentRepository) {
        this.stationRepository = stationRepository;
        this.assignmentRepository = assignmentRepository;
    }

    @Transactional(readOnly = true)
    public List<Station> getStations(boolean activeOnly) {
        return activeOnly
                ? stationRepository.findByActiveTrueOrderBySequenceOrderAscIdAsc()
                : stationRepository.findAllByOrderBySequenceOrderAscIdAsc();
    }

    @Transactional(readOnly = true)
    public Set<Long> getUsedStationIds() {
        if (assignmentRepository == null) {
            return Set.of();
        }
        return assignmentRepository.findDistinctUsedStationIds();
    }

    @Transactional
    public Station createStation(StationRequest req, String actor) {
        String code = req.getStationCode().trim().toUpperCase();
        String name = req.getStationName().trim();
        if (stationRepository.existsByStationCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Station code already exists: " + code);
        }
        if (stationRepository.existsByStationNameIgnoreCase(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Station name already exists: " + name);
        }
        Station s = new Station();
        s.setStationCode(code);
        s.setStationName(name);
        s.setSequenceOrder(req.getSequenceOrder() != null && req.getSequenceOrder() > 0 ? req.getSequenceOrder() : 1);
        s.setActive(req.getActive() == null || req.getActive());
        s.setCreatedBy(actor);
        return stationRepository.save(s);
    }

    @Transactional
    public Station updateStation(Long id, StationRequest req) {
        Station s = stationRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Station not found: " + id));
        String code = req.getStationCode().trim().toUpperCase();
        String name = req.getStationName().trim();
        if (!s.getStationCode().equalsIgnoreCase(code) && stationRepository.existsByStationCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Station code already exists: " + code);
        }
        if (!s.getStationName().equalsIgnoreCase(name) && stationRepository.existsByStationNameIgnoreCase(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONFLICT", "Station name already exists: " + name);
        }
        s.setStationCode(code);
        s.setStationName(name);
        if (req.getSequenceOrder() != null && req.getSequenceOrder() > 0) {
            s.setSequenceOrder(req.getSequenceOrder());
        }
        if (req.getActive() != null) {
            s.setActive(req.getActive());
        }
        return stationRepository.save(s);
    }

    @Transactional
    public void deleteStation(Long id) {
        Station s = stationRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                        "Station not found: " + id));
        if (assignmentRepository != null && assignmentRepository.existsByStationId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "STATION_IN_USE",
                    "Cannot delete station '" + s.getStationName()
                            + "' because components have already been scanned here. Disable it instead.");
        }
        stationRepository.delete(s);
    }
}
