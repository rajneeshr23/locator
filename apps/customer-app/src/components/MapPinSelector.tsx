import React, { useEffect } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Mapbox from '@rnmapbox/maps';
import { appConfig } from '../config/env';
import { Coordinate } from '../types/api';
import { colors, spacing } from './theme';

interface MapPinSelectorProps {
  coordinate: Coordinate;
  onSelectCoordinate: (next: Coordinate) => void;
}

export function MapPinSelector({ coordinate, onSelectCoordinate }: MapPinSelectorProps) {
  const hasToken = Boolean(appConfig.mapboxAccessToken);

  useEffect(() => {
    if (hasToken) {
      Mapbox.setAccessToken(appConfig.mapboxAccessToken);
    }
  }, [hasToken]);

  if (!hasToken) {
    return (
      <View style={styles.fallbackCard} testID="mapbox-token-missing-banner">
        <Text style={styles.fallbackTitle}>Mapbox Token Not Configured</Text>
        <Text style={styles.fallbackText}>
          Set MAPBOX_ACCESS_TOKEN in apps/customer-app/.env to render live Mapbox tiles. You can adjust the exact pin coordinates manually below.
        </Text>
        <Text style={styles.coordReadout}>
          Pin: {coordinate.latitude.toFixed(6)}, {coordinate.longitude.toFixed(6)}
        </Text>
      </View>
    );
  }

  return (
    <View style={styles.mapContainer}>
      <Mapbox.MapView
        style={styles.map}
        onPress={(feature: unknown) => {
          const geom = (feature as { geometry?: { coordinates?: number[] } })?.geometry;
          const coords = geom?.coordinates;
          if (coords && coords.length >= 2) {
            onSelectCoordinate({
              latitude: Number(coords[1].toFixed(6)),
              longitude: Number(coords[0].toFixed(6)),
              accuracyMeters: coordinate.accuracyMeters ?? 10,
            });
          }
        }}
      >
        <Mapbox.Camera
          zoomLevel={16}
          centerCoordinate={[coordinate.longitude, coordinate.latitude]}
        />
        <Mapbox.PointAnnotation
          id="destination-pin"
          coordinate={[coordinate.longitude, coordinate.latitude]}
          draggable
          onDragEnd={(feature: unknown) => {
            const geom = (feature as { geometry?: { coordinates?: number[] } })?.geometry;
            const coords = geom?.coordinates;
            if (coords && coords.length >= 2) {
              onSelectCoordinate({
                latitude: Number(coords[1].toFixed(6)),
                longitude: Number(coords[0].toFixed(6)),
                accuracyMeters: coordinate.accuracyMeters ?? 10,
              });
            }
          }}
        >
          <View style={styles.pinDot} />
        </Mapbox.PointAnnotation>
      </Mapbox.MapView>
    </View>
  );
}

const styles = StyleSheet.create({
  mapContainer: {
    height: 240,
    borderRadius: 12,
    overflow: 'hidden',
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.md,
  },
  map: {
    flex: 1,
  },
  pinDot: {
    width: 22,
    height: 22,
    borderRadius: 11,
    backgroundColor: colors.primary,
    borderWidth: 3,
    borderColor: '#FFFFFF',
  },
  fallbackCard: {
    backgroundColor: colors.warningBg,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.warning,
    padding: spacing.md,
    marginBottom: spacing.md,
  },
  fallbackTitle: {
    fontSize: 14,
    fontWeight: '700',
    color: colors.warning,
    marginBottom: 4,
  },
  fallbackText: {
    fontSize: 13,
    color: colors.text,
    marginBottom: 8,
  },
  coordReadout: {
    fontSize: 13,
    fontWeight: '600',
    color: colors.text,
  },
});
