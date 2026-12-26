package com.unitech.masterdata.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.unitech.masterdata.entity.StationComponentRequirement;
import com.unitech.masterdata.exception.ApiException;
import com.unitech.masterdata.repository.StationComponentRequirementRepository;

@RestController
@RequestMapping("/api")
public class StationConfigurationController {

    private final StationComponentRequirementRepository repository;

    public StationConfigurationController(StationComponentRequirementRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/station-configurations")
    public ResponseEntity<List<StationComponentRequirement>> getAllConfigurations() {
        return ResponseEntity.ok(repository.findAllByOrderByProductNumberAscSequenceNoAscStationIdAsc());
    }

    @GetMapping("/products/{productNumber}/station-configurations")
    public ResponseEntity<List<StationComponentRequirement>> getByProduct(@PathVariable String productNumber) {
        return ResponseEntity.ok(
                repository.findByProductNumberIgnoreCaseOrderBySequenceNoAscStationIdAscComponentNumberAsc(productNumber.trim()));
    }

    @PostMapping("/station-configurations")
    public ResponseEntity<StationComponentRequirement> createConfiguration(@RequestBody Map<String, Object> body) {
        String productNo = body.get("productNumber") != null ? String.valueOf(body.get("productNumber")).trim() : "";
        Long stationId = body.get("stationId") != null ? Long.valueOf(String.valueOf(body.get("stationId"))) : null;
        String stationCode = body.get("stationCode") != null ? String.valueOf(body.get("stationCode")).trim() : "ST";
        String stationName = body.get("stationName") != null ? String.valueOf(body.get("stationName")).trim() : "";
        int seqNo = body.get("sequenceNo") != null ? Integer.parseInt(String.valueOf(body.get("sequenceNo"))) : 1;
        String componentNo = body.get("componentNumber") != null ? String.valueOf(body.get("componentNumber")).trim() : "";
        BigDecimal qty = body.get("requiredQuantity") != null
                ? new BigDecimal(String.valueOf(body.get("requiredQuantity"))) : BigDecimal.ONE;

        if (productNo.isBlank() || stationId == null || stationName.isBlank() || componentNo.isBlank() || qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "productNumber, stationId, stationName, componentNumber, and positive requiredQuantity are required.");
        }

        StationComponentRequirement rule = new StationComponentRequirement();
        rule.setProductNumber(productNo);
        rule.setStationId(stationId);
        rule.setStationCode(stationCode);
        rule.setStationName(stationName);
        rule.setSequenceNo(seqNo);
        rule.setComponentNumber(componentNo);
        rule.setRequiredQuantity(qty);
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(rule));
    }

    @DeleteMapping("/station-configurations/{id}")
    public ResponseEntity<Void> deleteConfiguration(@PathVariable Long id) {
        repository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
