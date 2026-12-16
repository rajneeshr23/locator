package com.locator.location;

import com.locator.common.error.LocatorException;
import com.locator.location.config.LocationProperties;
import com.locator.location.domain.model.EstimationMode;
import com.locator.location.domain.model.LocationSource;
import com.locator.location.dto.CoordinateDto;
import com.locator.location.dto.CorridorSegmentDto;
import com.locator.location.dto.request.LocationObservationInput;
import com.locator.location.estimation.GeoMath;
import com.locator.location.estimation.LocationEstimationPipeline;
import com.locator.location.estimation.PartnerLocationState;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocationEstimationPipelineUnitTest {

    private final LocationProperties props = new LocationProperties(
            1800,
            30,
            300,
            80.0,
            350.0,
            120.0,
            25.0,
            45,
            60.0,
            0.045,
            15,
            25.0
    );

    private final LocationEstimationPipeline pipeline = new LocationEstimationPipeline(props);
    private final UUID deliveryId = UUID.randomUUID();
    private final UUID partnerId = UUID.randomUUID();

    @Test
    void rejectsStaleFutureAndUnusableAccuracyObservations() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");

        assertThatThrownBy(() -> pipeline.processObservation(
                deliveryId,
                partnerId,
                new LocationObservationInput(new CoordinateDto(12.9716, 77.5946, 8.0), 3.0, 90.0, LocationSource.GNSS, null, now.minusSeconds(305)),
                null,
                List.of(),
                now
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("stale");

        assertThatThrownBy(() -> pipeline.processObservation(
                deliveryId,
                partnerId,
                new LocationObservationInput(new CoordinateDto(12.9716, 77.5946, 8.0), 3.0, 90.0, LocationSource.GNSS, null, now.plusSeconds(35)),
                null,
                List.of(),
                now
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("future");

        assertThatThrownBy(() -> pipeline.processObservation(
                deliveryId,
                partnerId,
                new LocationObservationInput(new CoordinateDto(12.9716, 77.5946, 400.0), 3.0, 90.0, LocationSource.GNSS, null, now),
                null,
                List.of(),
                now
        ))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("accuracy");
    }

    @Test
    void kalmanFilterDampsNoisyPoorAccuracySpikeAndFlagsPoorAccuracy() {
        Instant t0 = Instant.parse("2026-12-16T10:00:00Z");
        Instant t1 = t0.plusSeconds(2);
        Instant t2 = t1.plusSeconds(2);

        PartnerLocationState s0 = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59460, 6.0), 2.0, 90.0, LocationSource.FUSED, null, t0),
                null, List.of(), t2
        );
        PartnerLocationState s1 = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59464, 6.0), 2.0, 90.0, LocationSource.FUSED, null, t1),
                s0, List.of(), t2
        );

        // Noisy spike ~80m north with poor 110m reported accuracy
        double rawSpikeLat = 12.97232;
        PartnerLocationState s2 = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(rawSpikeLat, 77.59466, 110.0), 2.0, 90.0, LocationSource.FUSED, null, t2),
                s1, List.of(), t2
        );

        assertThat(s2.estimationMode()).isEqualTo(EstimationMode.GPS_FILTERED);
        assertThat(s2.poorAccuracy()).isTrue();
        double rawOffset = GeoMath.haversineMeters(s1.estimatedLatitude(), s1.estimatedLongitude(), rawSpikeLat, 77.59466);
        double filteredOffset = GeoMath.haversineMeters(s1.estimatedLatitude(), s1.estimatedLongitude(), s2.estimatedLatitude(), s2.estimatedLongitude());
        assertThat(filteredOffset).isLessThan(rawOffset * 0.25);
        assertThat(s2.confidenceScore()).isLessThanOrEqualTo(0.55);
    }

    @Test
    void snapsFilteredCoordinateOntoNearbyAccessCorridor() {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        CorridorSegmentDto gateLane = new CorridorSegmentDto(
                "Blue Gate Approach",
                new CoordinateDto(12.97160, 77.59450, 5.0),
                new CoordinateDto(12.97160, 77.59490, 5.0)
        );

        // ~11 meters north of corridor line
        PartnerLocationState snapped = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97170, 77.59470, 8.0), 1.5, 90.0, LocationSource.FUSED, null, now),
                null, List.of(gateLane), now
        );

        assertThat(snapped.estimationMode()).isEqualTo(EstimationMode.MAP_MATCHED);
        assertThat(snapped.source()).isEqualTo(LocationSource.MAP_MATCHED);
        assertThat(Math.abs(snapped.estimatedLatitude() - 12.97160)).isLessThan(0.00003);
        assertThat(snapped.confidenceScore()).isGreaterThanOrEqualTo(0.85);
    }

    @Test
    void deadReckoningAdvancesBrieflyThenDecaysConfidenceAndStopsExtrapolatingPastLimit() {
        Instant t0 = Instant.parse("2026-12-16T10:00:00Z");
        Instant now = t0.plusSeconds(60);

        PartnerLocationState gnssAnchor = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59460, 5.0), 1.4, 0.0, LocationSource.GNSS, null, t0),
                null, List.of(), now
        );

        PartnerLocationState dr5s = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59460, 150.0), 1.2, 0.0, LocationSource.DEAD_RECKONING, 6, t0.plusSeconds(5)),
                gnssAnchor, List.of(), now
        );
        PartnerLocationState dr25s = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59460, 160.0), 1.2, 0.0, LocationSource.DEAD_RECKONING, 10, t0.plusSeconds(25)),
                dr5s, List.of(), now
        );
        PartnerLocationState dr50s = pipeline.processObservation(
                deliveryId, partnerId,
                new LocationObservationInput(new CoordinateDto(12.97160, 77.59460, 160.0), 1.2, 0.0, LocationSource.DEAD_RECKONING, 10, t0.plusSeconds(50)),
                dr25s, List.of(), now
        );

        assertThat(dr5s.estimationMode()).isEqualTo(EstimationMode.DEAD_RECKONING);
        assertThat(dr5s.estimatedLatitude()).isGreaterThan(gnssAnchor.estimatedLatitude());
        assertThat(dr25s.confidenceScore()).isLessThan(dr5s.confidenceScore());
        // Beyond maxDeadReckoningSeconds (45s), blind propagation stops and confidence drops to minimum floor
        assertThat(dr50s.estimatedLatitude()).isEqualTo(dr25s.estimatedLatitude());
        assertThat(dr50s.confidenceScore()).isLessThan(dr25s.confidenceScore());
        assertThat(dr50s.confidenceScore()).isLessThanOrEqualTo(0.15);
    }
}
