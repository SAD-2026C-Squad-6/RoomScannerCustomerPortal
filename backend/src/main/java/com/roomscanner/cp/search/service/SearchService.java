package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.api.SearchApi;
import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.search.dto.CityResponse;
import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.error.ApiException;
import com.roomscanner.cp.shared.error.CommonErrorCodes;
import com.roomscanner.cp.shared.partner.PartnerClient;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.ZoneId;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cities, search and room lists. Implements the internal API (for the controller) and {@link SearchApi} (for other
 * modules). Cities are read from CP's own {@code city} table; search and room lists are asked from the Provider
 * Portal and returned unchanged.
 */
@Service
public class SearchService implements SearchInternalApi, SearchApi {

    /** How long a customer waits for the Provider Portal before seeing PARTNER_TIMEOUT (contract §4). */
    static final Duration PARTNER_WAIT = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(SearchService.class);

    private final CityRepository cities;
    private final PartnerClient partner;
    private final Duration partnerWait;
    // Each PP call runs on its own light (virtual) thread, so this thread can stop waiting after partnerWait.
    private final ExecutorService partnerCalls = Executors.newVirtualThreadPerTaskExecutor();

    @Autowired
    public SearchService(CityRepository cities, PartnerClient partner) {
        this(cities, partner, PARTNER_WAIT);
    }

    /** For tests: a shorter wait, so a "too slow" partner doesn't take 5 s. */
    SearchService(CityRepository cities, PartnerClient partner, Duration partnerWait) {
        this.cities = cities;
        this.partner = partner;
        this.partnerWait = partnerWait;
    }

    /** When the app stops: stops the PP calls still running, so no thread is left behind (Minh, PR #110). */
    @PreDestroy
    void close() {
        partnerCalls.shutdownNow();
    }

    @Override
    @Transactional(readOnly = true)
    public CityListResponse listCities() {
        return new CityListResponse(cities.findAllByOrderByNameAsc().stream()
                .map(c -> new CityResponse(c.getCityId(), c.getName(), c.getCountryCode(), c.getTimeZone()))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ZoneId timeZoneOf(String cityId) {
        return cities.findById(cityId)
                .map(c -> ZoneId.of(c.getTimeZone()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, CommonErrorCodes.NOT_FOUND, "Unknown city."));
    }

    @Override
    public SearchResult search(SearchQuery query) {
        return askPartner(() -> partner.search(query));
    }

    @Override
    public RoomList providerRooms(String providerId, SearchQuery query) {
        return askPartner(() -> partner.providerRooms(providerId, query));
    }

    /**
     * Runs one PP call and waits at most {@code partnerWait}. Too slow: 504 PARTNER_TIMEOUT. PP refused our
     * credentials (401) or failed (5xx): 502 PARTNER_UNAVAILABLE. PP's INVALID_REQUEST: 400 VALIDATION_FAILED, the
     * same code as CP's own checks, with PP's message and field details. PP's other errors (404, ...) pass through.
     */
    private <T> T askPartner(Supplier<T> call) {
        Future<T> answer = partnerCalls.submit(call::get);
        try {
            return answer.get(partnerWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            answer.cancel(true);
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, CommonErrorCodes.PARTNER_TIMEOUT,
                    "The accommodation partner did not answer in time. Please try again.");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ApiException partnerError
                    && partnerError.status() != HttpStatus.UNAUTHORIZED
                    && !partnerError.status().is5xxServerError()) {
                if ("INVALID_REQUEST".equals(partnerError.code())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, CommonErrorCodes.VALIDATION_FAILED,
                            partnerError.getMessage(), partnerError.details());
                }
                throw partnerError;
            }
            log.warn("The Provider Portal failed", e.getCause());
            throw unavailable();
        } catch (InterruptedException e) {
            answer.cancel(true); // nobody waits for the answer any more, so stop the call too
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, CommonErrorCodes.PARTNER_UNAVAILABLE,
                "The accommodation partner is not available. Please try again later.");
    }
}
