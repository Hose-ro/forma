package com.olvenio.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.olvenio.shared.security.ApiRequestFilter;
import com.olvenio.shared.security.RequestLimits;
import com.olvenio.shared.security.SessionRevocations;

class DatabaseSleepTest {
    private static final long HOUR = 3_600_000, MINUTE = 60_000;
    private static final long TEN_PAST = 100 * HOUR + 10 * MINUTE, ONE_PAST = 100 * HOUR + MINUTE;

    @AfterEach void reset() { DatabaseSleep.enabled = false; DatabaseSleep.lastRequestAt(0); }

    @Test void jobsRunWhileVisitorsAreAroundAndOnlyAtTheTopOfTheHourOtherwise() {
        DatabaseSleep.enabled = true;
        DatabaseSleep.lastRequestAt(TEN_PAST - MINUTE);
        assertThat(DatabaseSleep.letItSleep(TEN_PAST)).isFalse();
        DatabaseSleep.lastRequestAt(0);
        assertThat(DatabaseSleep.letItSleep(TEN_PAST)).isTrue();
        assertThat(DatabaseSleep.letItSleep(ONE_PAST)).isFalse();
    }

    @Test void offUnlessConfigured() {
        assertThat(DatabaseSleep.letItSleep(TEN_PAST)).isFalse();
    }

    /** Health probes and rejected scanners must not keep the database awake; shoppers and payment webhooks do. */
    @ParameterizedTest
    @CsvSource({"/api/v1/health,,true", "/api/v1/products,,true", "/api/v1/products,secret,false",
            "/api/v1/webhooks/stripe,,false"})
    void onlyServedRequestsCountAsActivity(String path, String secret, boolean sleeps) throws Exception {
        DatabaseSleep.enabled = true;
        DatabaseSleep.lastRequestAt(0);
        var request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        if (secret != null) request.addHeader(ApiRequestFilter.PROXY_SECRET_HEADER, secret);
        new ApiRequestFilter(new RequestLimits(), new ObjectMapper(), "secret", new SessionRevocations())
                .doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        long outsideWindow = System.currentTimeMillis();
        while (outsideWindow / MINUTE % 60 < DatabaseSleep.IDLE_WINDOW_MINUTES) outsideWindow += MINUTE;
        assertThat(DatabaseSleep.letItSleep(outsideWindow)).isEqualTo(sleeps);
    }
}
