package com.roomscanner.cp.account.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of the {@code country} table (data dictionary: country): the selectable country-of-residence list.
 * JPA entities live in the module's {@code repository} package and never leave the module: controllers
 * return DTOs.
 */
@Entity
@Table(name = "country")
public class Country {

    @Id
    @Column(name = "country_code", length = 2)
    @JdbcTypeCode(SqlTypes.CHAR) // the column is char(2); without this Hibernate expects varchar and refuses to start
    private String countryCode;

    @Column(name = "name", nullable = false)
    private String name;

    protected Country() {
        // for JPA
    }

    public Country(String countryCode, String name) {
        this.countryCode = countryCode;
        this.name = name;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getName() {
        return name;
    }
}
