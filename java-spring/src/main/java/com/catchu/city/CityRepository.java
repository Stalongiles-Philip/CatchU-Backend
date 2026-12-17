package com.catchu.city;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface CityRepository extends JpaRepository<City, Long> {

    /** Spring Data escapes % and _ in the prefix, so they do not act as wildcards. */
    List<City> findTop20ByNameStartingWithIgnoreCaseOrderByNameAscIdAsc(String prefix);
}
