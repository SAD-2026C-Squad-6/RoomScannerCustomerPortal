package com.roomscanner.cp.search.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of the {@code city} table (data dictionary: city): CP's copy of the Provider Portal's city list, with
 * the same ids PP uses ("VN-HCM"). The rows come from our migrations, and PP's own list is taken over at every start
 * with the real partner ({@code CityListFetch}).
 */
@Entity
@Table(name = "city")
public class City {

    @Id
    @Column(name = "city_id")
    private String cityId;

    @Column(name = "country_code", length = 2, nullable = false)
    @JdbcTypeCode(SqlTypes.CHAR) // the column is char(2), as in Country
    private String countryCode;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "time_zone", nullable = false)
    private String timeZone;

    protected City() {
        // for JPA
    }

    public City(String cityId, String countryCode, String name, String timeZone) {
        this.cityId = cityId;
        this.countryCode = countryCode;
        this.name = name;
        this.timeZone = timeZone;
    }

    /** What PP may change about a city. The ID, which holds the country, never changes. */
    public void update(String name, String timeZone) {
        this.name = name;
        this.timeZone = timeZone;
    }

    public String getCityId() {
        return cityId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getName() {
        return name;
    }

    public String getTimeZone() {
        return timeZone;
    }
}
