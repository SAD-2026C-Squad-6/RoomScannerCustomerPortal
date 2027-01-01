package com.roomscanner.cp.search.service;

import com.roomscanner.cp.search.repository.City;
import com.roomscanner.cp.search.repository.CityRepository;
import com.roomscanner.cp.shared.partner.PartnerClient;
import java.time.Duration;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Asks PP for its city list once after every start, in the background, and brings our copy up to date (agreement G9: PP
 * owns the list, CP fetches it and keeps a copy). Our migrations already load PP's cities, so the pages have a list
 * before the answer comes, and also when none comes.
 *
 * <p>A new time zone counts from the next calculation on. Reminders that are already planned keep their time until the
 * event is edited.
 *
 * <p>Only with the real partner: the stub's list is our own. Tests switch it off with {@code cp.search.city-fetch=false}.
 */
@Component
@ConditionalOnProperty(name = "cp.partner.client", havingValue = "kafka")
@ConditionalOnProperty(name = "cp.search.city-fetch", havingValue = "true", matchIfMissing = true)
class CityListFetch implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(CityListFetch.class);
    private static final int TRIES = 5;

    private final PartnerClient partner;
    private final CityRepository cities;
    private final Duration firstWait;
    private final Duration pause;
    private volatile Thread worker;

    @Autowired
    CityListFetch(PartnerClient partner, CityRepository cities) {
        // Kafka takes about 7 s to give us our place in the consumer group. PP's answer can't reach us before that.
        this(partner, cities, Duration.ofSeconds(15), Duration.ofMinutes(1));
    }

    CityListFetch(PartnerClient partner, CityRepository cities, Duration firstWait, Duration pause) {
        this.partner = partner;
        this.cities = cities;
        this.firstWait = firstWait;
        this.pause = pause;
    }

    @Override
    public void start() {
        worker = Thread.ofVirtual().name("city-list-fetch").start(this::fetch);
    }

    @Override
    public void stop() {
        if (worker != null) {
            worker.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return worker != null && worker.isAlive();
    }

    private void fetch() {
        for (int attempt = 1; attempt <= TRIES; attempt++) {
            try {
                Thread.sleep(attempt == 1 ? firstWait : pause);
                update(partner.cities());
                return;
            } catch (InterruptedException e) {
                return; // the backend is stopping
            } catch (RuntimeException e) {
                if (Thread.currentThread().isInterrupted()) {
                    return; // the backend is stopping
                }
                log.warn("PP's city list is not fetched (try {} of {}); our own copy is used. Cause: {}", attempt, TRIES,
                        e.getMessage());
            }
        }
    }

    private void update(List<PartnerClient.City> theirs) {
        Map<String, City> notListed = cities.findAll().stream()
                .collect(Collectors.toMap(City::getCityId, Function.identity(), (one, other) -> one, TreeMap::new));
        Set<String> seen = new HashSet<>();
        int added = 0;
        int changed = 0;
        int skipped = 0;
        for (PartnerClient.City city : theirs) {
            City ours = notListed.remove(city.cityId());
            if (!seen.add(city.cityId())) {
                log.warn("Skipped a city of PP's list: this ID is already in it. {}", city);
                skipped++;
            } else if (!isUsable(city)) {
                log.warn("Skipped a city of PP's list: its ID, country and time zone don't fit. {}", city);
                skipped++;
            } else if (ours == null) {
                if (save(new City(city.cityId(), city.countryCode(), city.name(), city.timeZone()), city)) {
                    log.info("PP has a new city: {}", city);
                    added++;
                } else {
                    skipped++;
                }
            } else if (!ours.getName().equals(city.name()) || !ours.getTimeZone().equals(city.timeZone())) {
                String before = ours.getName() + ", " + ours.getTimeZone();
                ours.update(city.name(), city.timeZone());
                if (save(ours, city)) {
                    log.info("PP changed {}: from {} to {}, {}", city.cityId(), before, city.name(), city.timeZone());
                    changed++;
                } else {
                    skipped++;
                }
            }
        }
        if (!notListed.isEmpty()) {
            // Never deleted: an event can point at the city.
            log.warn("PP no longer lists {}. We keep them.", notListed.keySet());
        }
        log.info("PP's city list: {} cities, {} added, {} changed, {} skipped", theirs.size(), added, changed, skipped);
    }

    /** The ID is {@code {country}-{code}}, and the time zone is one that Java knows (External contract §4). */
    private static boolean isUsable(PartnerClient.City city) {
        return city.cityId().startsWith(city.countryCode() + "-")
                && ZoneId.getAvailableZoneIds().contains(city.timeZone());
    }

    /** Each city is saved on its own, so one that the database refuses (an unknown country) doesn't stop the others. */
    private boolean save(City ours, PartnerClient.City theirs) {
        try {
            cities.save(ours);
            return true;
        } catch (DataIntegrityViolationException e) {
            log.warn("Skipped a city of PP's list: our database refuses it. {} Cause: {}", theirs,
                    e.getMostSpecificCause().getMessage());
            return false;
        }
    }
}
