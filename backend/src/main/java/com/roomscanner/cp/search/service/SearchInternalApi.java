package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.dto.CityListResponse;
import com.roomscanner.cp.shared.partner.PartnerClient.RoomList;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchQuery;
import com.roomscanner.cp.shared.partner.PartnerClient.SearchResult;

/**
 * Search's internal API: what this module's own controllers call. Other modules use {@code api.SearchApi}.
 *
 * <p>Search and room lists return the Provider Portal's answer unchanged (contract §4: CP adds nothing of its own).
 */
public interface SearchInternalApi {

    /** CP's copy of the Provider Portal's city list, sorted by name. */
    CityListResponse listCities();

    /** Providers that match the query, in PP's order, with {@code nextCursor}. */
    SearchResult search(SearchQuery query);

    /** One provider's rooms that match the same filters as the search. */
    RoomList providerRooms(String providerId, SearchQuery query);
}
