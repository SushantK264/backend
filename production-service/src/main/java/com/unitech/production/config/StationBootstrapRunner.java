package com.unitech.production.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.unitech.production.entity.Station;
import com.unitech.production.repository.StationRepository;

@Configuration
public class StationBootstrapRunner {

    @Bean
    public CommandLineRunner seedDefaultStations(StationRepository stationRepository) {
        return args -> {
            if (stationRepository.count() == 0) {
                create(stationRepository, "ST-01", "Station 1", 1);
                create(stationRepository, "ST-02", "Station 2", 2);
                create(stationRepository, "ST-03", "Station 3", 3);
            }
        };
    }

    private void create(StationRepository repo, String code, String name, int seq) {
        Station s = new Station();
        s.setStationCode(code);
        s.setStationName(name);
        s.setSequenceOrder(seq);
        s.setActive(true);
        s.setCreatedBy("SYSTEM");
        repo.save(s);
    }
}
