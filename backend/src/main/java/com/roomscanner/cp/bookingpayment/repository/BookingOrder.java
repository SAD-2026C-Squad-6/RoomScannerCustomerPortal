package com.roomscanner.cp.bookingpayment.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One row of {@code booking_order} (data dictionary section 9). PR 1 only creates drafts; the payment (PR 2) and
 * the booking command (PR 3) move the status on. Reading for the pages goes through {@link BookingReadRepository}.
 */
@Entity
@Table(name = "booking_order")
public class BookingOrder {

    @Id
    @Column(name = "order_id")
    private UUID orderId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "provider_id", nullable = false)
    private String providerId;

    @Column(name = "room_id", nullable = false)
    private String roomId;

    @Column(name = "quote_id", nullable = false, length = 64)
    private String quoteId;

    @Column(name = "quote_expires_at", nullable = false)
    private Instant quoteExpiresAt;

    @Column(name = "check_in", nullable = false)
    private LocalDate checkIn;

    @Column(name = "check_out", nullable = false)
    private LocalDate checkOut;

    @Column(name = "property_time_zone", nullable = false)
    private String propertyTimeZone;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    @Column(name = "adults", nullable = false)
    private int adults;

    @Column(name = "children", nullable = false)
    private int children;

    /** Who checks in. PP shows it to the receptionist. */
    @Column(name = "guest_name", nullable = false, length = 100)
    private String guestName;

    @Column(name = "membership_at_quote", nullable = false)
    private String membershipAtQuote;

    @Column(name = "discount_package_id")
    private String discountPackageId;

    @Column(name = "discount_package_version")
    private Integer discountPackageVersion;

    @Column(name = "subtotal_minor", nullable = false)
    private long subtotalMinor;

    @Column(name = "discount_minor", nullable = false)
    private long discountMinor;

    @Column(name = "total_minor", nullable = false)
    private long totalMinor;

    @Column(name = "currency", nullable = false, length = 3)
    @JdbcTypeCode(SqlTypes.CHAR) // the column is char(3)
    private String currency;

    /** The quote's names and images as JSON: the order's copy, shown even if PP renames the room later. */
    @Column(name = "room_snapshot", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String roomSnapshot;

    @Column(name = "status", nullable = false)
    private String status;

    // Filled by the database defaults.
    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private Instant updatedAt;

    protected BookingOrder() {
        // for JPA
    }

    /** A new DRAFT order with a fresh id. The amounts are in minor units of {@code currency}. */
    public static BookingOrder draft(UUID customerId, String providerId, String roomId, String quoteId,
            Instant quoteExpiresAt, LocalDate checkIn, LocalDate checkOut, String propertyTimeZone, int quantity,
            int adults, int children, String guestName, String membershipAtQuote, String discountPackageId,
            Integer discountPackageVersion, long subtotalMinor, long discountMinor, long totalMinor, String currency,
            String roomSnapshot) {
        BookingOrder order = new BookingOrder();
        order.orderId = UUID.randomUUID();
        order.customerId = customerId;
        order.providerId = providerId;
        order.roomId = roomId;
        order.quoteId = quoteId;
        order.quoteExpiresAt = quoteExpiresAt;
        order.checkIn = checkIn;
        order.checkOut = checkOut;
        order.propertyTimeZone = propertyTimeZone;
        order.quantity = quantity;
        order.adults = adults;
        order.children = children;
        order.guestName = guestName;
        order.membershipAtQuote = membershipAtQuote;
        order.discountPackageId = discountPackageId;
        order.discountPackageVersion = discountPackageVersion;
        order.subtotalMinor = subtotalMinor;
        order.discountMinor = discountMinor;
        order.totalMinor = totalMinor;
        order.currency = currency;
        order.roomSnapshot = roomSnapshot;
        order.status = "DRAFT";
        return order;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getProviderId() {
        return providerId;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getQuoteId() {
        return quoteId;
    }

    public Instant getQuoteExpiresAt() {
        return quoteExpiresAt;
    }

    public LocalDate getCheckIn() {
        return checkIn;
    }

    public LocalDate getCheckOut() {
        return checkOut;
    }

    public String getPropertyTimeZone() {
        return propertyTimeZone;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getAdults() {
        return adults;
    }

    public int getChildren() {
        return children;
    }

    public String getGuestName() {
        return guestName;
    }

    public String getMembershipAtQuote() {
        return membershipAtQuote;
    }

    public String getDiscountPackageId() {
        return discountPackageId;
    }

    public Integer getDiscountPackageVersion() {
        return discountPackageVersion;
    }

    public long getSubtotalMinor() {
        return subtotalMinor;
    }

    public long getDiscountMinor() {
        return discountMinor;
    }

    public long getTotalMinor() {
        return totalMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public String getRoomSnapshot() {
        return roomSnapshot;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
