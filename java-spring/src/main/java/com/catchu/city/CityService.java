package com.catchu.city;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class CityService {

    private final CityRepository cities;

    CityService(CityRepository cities) {
        this.cities = cities;
    }

    List<CityResponse> search(String query) {
        return cities.findTop20ByNameStartingWithIgnoreCaseOrderByNameAscIdAsc(query.strip()).stream()
                .map(City::toResponse)
                .toList();
    }

    public Map<Long, CityResponse> findByIds(Collection<Long> ids) {
        return cities.findAllById(ids).stream()
                .map(City::toResponse)
                .collect(Collectors.toMap(CityResponse::id, Function.identity()));
    }
}
