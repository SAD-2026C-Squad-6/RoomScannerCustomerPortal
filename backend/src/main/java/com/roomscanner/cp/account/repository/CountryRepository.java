package com.roomscanner.cp.account.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Data access for {@code country}. Only the account module's services use it. */
public interface CountryRepository extends JpaRepository<Country, String> {

    List<Country> findAllByOrderByNameAsc();
}
