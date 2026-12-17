package com.catchu.city;

import com.catchu.auth.CurrentUser;
import com.catchu.shared.ItemList;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CityController {

    private final CityService cities;

    CityController(CityService cities) {
        this.cities = cities;
    }

    @GetMapping("/v1/cities")
    ItemList<CityResponse> search(
            @CurrentUser UUID userId, @RequestParam(defaultValue = "") String query) {
        return new ItemList<>(cities.search(query));
    }
}
