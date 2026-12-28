package com.roomscanner.cp.search.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code city}. Only the search module's services use it. */
public interface CityRepository extends JpaRepository<City, String> {

    List<City> findAllByOrderByNameAsc();

    List<City> findAllByTimeZoneOrderByNameAsc(String timeZone);
}
