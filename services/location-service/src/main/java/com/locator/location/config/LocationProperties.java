package com.locator.location.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "locator.location")
public record LocationProperties(
        long redisTtlSeconds,
        long maxFutureSkewSeconds,
        long maxObservationAgeSeconds,
        double poorAccuracyThresholdMeters,
        double maxAcceptedAccuracyMeters,
        double gnssDegradedAccuracyMeters,
        double snapRadiusMeters,
        long maxDeadReckoningSeconds,
        double maxDeadReckoningDriftMeters,
        double deadReckoningDecayRate,
        long historySampleMinIntervalSeconds,
        double historySampleMinDistanceMeters
) {
}
