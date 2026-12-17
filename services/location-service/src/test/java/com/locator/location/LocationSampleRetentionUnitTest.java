package com.locator.location;

import com.locator.location.repository.LocationSampleRepository;
import com.locator.location.service.LocationSampleRetentionService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocationSampleRetentionUnitTest {

    @Test
    void purgesExpiredSamplesInBoundedBatchesAndStopsWhenBatchNotFull() {
        LocationSampleRepository repo = Mockito.mock(LocationSampleRepository.class);
        Instant now = Instant.parse("2026-12-17T07:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        LocationSampleRetentionService service = new LocationSampleRetentionService(
                repo, true, 30, 100, 5, fixedClock
        );

        Instant expectedCutoff = Instant.parse("2026-11-17T07:00:00Z");
        when(repo.deleteExpiredBatch(eq(expectedCutoff), eq(100))).thenReturn(100, 37);

        int deleted = service.purgeExpiredSamplesNow();
        assertThat(deleted).isEqualTo(137);
        verify(repo, times(2)).deleteExpiredBatch(eq(expectedCutoff), eq(100));
    }

    @Test
    void scheduledPurgeSkipsExecutionWhenDisabled() {
        LocationSampleRepository repo = Mockito.mock(LocationSampleRepository.class);
        LocationSampleRetentionService service = new LocationSampleRetentionService(
                repo, false, 30, 100, 5, Clock.systemUTC()
        );
        assertThat(service.scheduledPurge()).isZero();
        verify(repo, times(0)).deleteExpiredBatch(any(), eq(100));
    }
}
