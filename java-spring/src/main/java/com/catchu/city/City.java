package com.catchu.city;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "cities")
class City {

    @Id private Long id;
    private String name;
    private String state;
    private String countryCode;

    protected City() {} // for JPA

    CityResponse toResponse() {
        return new CityResponse(id, name, state, countryCode);
    }
}
