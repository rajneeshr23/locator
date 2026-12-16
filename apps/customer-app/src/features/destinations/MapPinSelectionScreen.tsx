import React, { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useQuery } from '@tanstack/react-query';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { MapPinSelector } from '../../components/MapPinSelector';
import { PrimaryButton } from '../../components/PrimaryButton';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { geospatialApi } from '../../services/geospatialApi';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { validateCoordinatePair } from '../../utils/validation';

const NUDGE_STEP = 0.0001; // ~11 meters

export function MapPinSelectionScreen({ navigation }: AppScreenProps<'MapPinSelection'>) {
  const { coordinate, buildingId, patchDraft } = useDestinationDraftStore();
  const [latInput, setLatInput] = useState(String(coordinate.latitude));
  const [lonInput, setLonInput] = useState(String(coordinate.longitude));
  const [coordError, setCoordError] = useState<string | null>(null);

  const geofenceQuery = useQuery({
    queryKey: ['geofence', buildingId, coordinate.latitude, coordinate.longitude],
    queryFn: () => geospatialApi.checkGeofence(buildingId!, coordinate, 50),
    enabled: Boolean(buildingId),
  });

  const applyCoordinates = (lat: number, lon: number) => {
    const fixedLat = Number(lat.toFixed(6));
    const fixedLon = Number(lon.toFixed(6));
    setLatInput(String(fixedLat));
    setLonInput(String(fixedLon));
    setCoordError(null);
    patchDraft({
      coordinate: {
        latitude: fixedLat,
        longitude: fixedLon,
        accuracyMeters: coordinate.accuracyMeters ?? 10,
      },
    });
  };

  const handleApplyManual = () => {
    const check = validateCoordinatePair(latInput, lonInput);
    if (!check.valid || check.latitude === undefined || check.longitude === undefined) {
      setCoordError(check.error ?? 'Invalid coordinates');
      return;
    }
    applyCoordinates(check.latitude, check.longitude);
  };

  const handleContinue = () => {
    const check = validateCoordinatePair(latInput, lonInput);
    if (!check.valid || check.latitude === undefined || check.longitude === undefined) {
      setCoordError(check.error ?? 'Invalid coordinates');
      return;
    }
    applyCoordinates(check.latitude, check.longitude);
    navigation.navigate('AddressDetails');
  };

  return (
    <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
      <WizardHeader
        step={2}
        title="Confirm Map Pin"
        subtitle="Move the pin on the map or fine-tune coordinates manually to your exact gate."
      />

      <MapPinSelector
        coordinate={coordinate}
        onSelectCoordinate={(next) => applyCoordinates(next.latitude, next.longitude)}
      />

      {buildingId && geofenceQuery.data ? (
        <View style={styles.geofenceCard}>
          <Text style={styles.geofenceText}>
            {geofenceQuery.data.insideBoundary
              ? 'Pin is inside the mapped complex boundary.'
              : `Pin is ${geofenceQuery.data.distanceMeters}m from the complex boundary.`}
          </Text>
        </View>
      ) : null}

      <Text style={styles.sectionTitle}>Manual Coordinate Adjustment</Text>
      <View style={styles.row}>
        <View style={styles.half}>
          <FormField
            testID="input-latitude"
            label="Latitude"
            value={latInput}
            onChangeText={setLatInput}
            keyboardType="numeric"
          />
        </View>
        <View style={styles.half}>
          <FormField
            testID="input-longitude"
            label="Longitude"
            value={lonInput}
            onChangeText={setLonInput}
            keyboardType="numeric"
          />
        </View>
      </View>

      {coordError ? <Text style={styles.errorText}>{coordError}</Text> : null}

      <View style={styles.nudgeRow}>
        <Pressable
          style={styles.nudgeBtn}
          onPress={() => applyCoordinates(coordinate.latitude + NUDGE_STEP, coordinate.longitude)}
        >
          <Text style={styles.nudgeText}>North +11m</Text>
        </Pressable>
        <Pressable
          style={styles.nudgeBtn}
          onPress={() => applyCoordinates(coordinate.latitude - NUDGE_STEP, coordinate.longitude)}
        >
          <Text style={styles.nudgeText}>South -11m</Text>
        </Pressable>
        <Pressable
          style={styles.nudgeBtn}
          onPress={() => applyCoordinates(coordinate.latitude, coordinate.longitude + NUDGE_STEP)}
        >
          <Text style={styles.nudgeText}>East +11m</Text>
        </Pressable>
        <Pressable
          style={styles.nudgeBtn}
          onPress={() => applyCoordinates(coordinate.latitude, coordinate.longitude - NUDGE_STEP)}
        >
          <Text style={styles.nudgeText}>West -11m</Text>
        </Pressable>
      </View>

      <View style={styles.btnGroup}>
        <PrimaryButton
          title="Apply Manual Coordinates"
          variant="secondary"
          onPress={handleApplyManual}
        />
        <View style={styles.spacer} />
        <PrimaryButton
          testID="btn-pin-continue"
          title="Continue to Address Details"
          onPress={handleContinue}
        />
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    padding: spacing.md,
    backgroundColor: colors.background,
  },
  geofenceCard: {
    backgroundColor: '#EDF5FF',
    borderRadius: 8,
    padding: 10,
    marginBottom: spacing.md,
  },
  geofenceText: {
    fontSize: 13,
    color: colors.primaryDark,
    fontWeight: '600',
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.text,
    marginBottom: spacing.sm,
  },
  row: {
    flexDirection: 'row',
    gap: 12,
  },
  half: {
    flex: 1,
  },
  errorText: {
    color: colors.danger,
    fontSize: 13,
    marginBottom: spacing.sm,
  },
  nudgeRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
    marginBottom: spacing.md,
  },
  nudgeBtn: {
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 8,
  },
  nudgeText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.text,
  },
  btnGroup: {
    marginTop: spacing.sm,
  },
  spacer: {
    height: spacing.sm,
  },
});
