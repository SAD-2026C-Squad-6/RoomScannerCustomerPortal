package com.roomscanner.cp.bookingpayment.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingOrderRepository extends JpaRepository<BookingOrder, UUID> {

    /** Whether CP accepts this currency (the {@code currency} table: USD, VND, AUD). */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM currency WHERE code = :code)", nativeQuery = true)
    boolean currencyExists(@Param("code") String code);
}
