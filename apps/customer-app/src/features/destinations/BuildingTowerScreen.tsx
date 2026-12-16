import React, { useState } from 'react';
import { ScrollView, StyleSheet, Switch, Text, View } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { useCreateBuildingMutation } from '../../hooks/useLocatorQueries';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';

export function BuildingTowerScreen({ navigation }: AppScreenProps<'BuildingTower'>) {
  const draft = useDestinationDraftStore();
  const [buildingName, setBuildingName] = useState(draft.buildingName);
  const [tower, setTower] = useState(draft.tower);
  const [floor, setFloor] = useState(draft.floor);
  const [flatNumber, setFlatNumber] = useState(draft.flatNumber);
  const [hasMultipleGates, setHasMultipleGates] = useState(draft.hasMultipleGates);
  const [registerInMap, setRegisterInMap] = useState(false);

  const createBuildingMutation = useCreateBuildingMutation();

  const handleNext = async () => {
    let resolvedBuildingId = draft.buildingId;
    const trimmedBuilding = buildingName.trim();

    if (!resolvedBuildingId && registerInMap && trimmedBuilding) {
      const created = await createBuildingMutation.mutateAsync({
        name: trimmedBuilding,
        address: draft.address,
        category: 'APARTMENT_COMPLEX',
        centroid: draft.coordinate,
      });
      resolvedBuildingId = created.id;
    }

    draft.patchDraft({
      buildingId: resolvedBuildingId,
      buildingName: trimmedBuilding,
      tower: tower.trim(),
      floor: floor.trim(),
      flatNumber: flatNumber.trim(),
      hasMultipleGates,
    });

    navigation.navigate('EntranceSelection');
  };

  return (
    <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
      <WizardHeader
        step={4}
        title="Building & Flat Details"
        subtitle="Help delivery partners reach the right tower and flat inside large societies."
      />

      <LoadingErrorView
        error={createBuildingMutation.error ? (createBuildingMutation.error as Error).message : null}
      />

      <FormField
        testID="input-building-name"
        label="Society / Building Name"
        value={buildingName}
        onChangeText={setBuildingName}
        placeholder="e.g. Green Residency"
      />

      <View style={styles.row}>
        <View style={styles.half}>
          <FormField
            testID="input-tower"
            label="Tower / Block"
            value={tower}
            onChangeText={setTower}
            placeholder="e.g. Tower B"
          />
        </View>
        <View style={styles.half}>
          <FormField
            testID="input-floor"
            label="Floor"
            value={floor}
            onChangeText={setFloor}
            placeholder="e.g. 4"
          />
        </View>
      </View>

      <FormField
        testID="input-flat-number"
        label="Flat / Unit / Shop Number"
        value={flatNumber}
        onChangeText={setFlatNumber}
        placeholder="e.g. B-402"
      />

      <View style={styles.switchCard}>
        <View style={styles.switchTextWrap}>
          <Text style={styles.switchTitle}>Does this complex have multiple gates?</Text>
          <Text style={styles.switchSub}>
            We will prioritize entrance-level guidance for your delivery partner.
          </Text>
        </View>
        <Switch value={hasMultipleGates} onValueChange={setHasMultipleGates} />
      </View>

      {!draft.buildingId && buildingName.trim().length > 0 ? (
        <View style={styles.switchCard}>
          <View style={styles.switchTextWrap}>
            <Text style={styles.switchTitle}>Add building to shared Locator map?</Text>
            <Text style={styles.switchSub}>
              Submitted buildings start as UNVERIFIED until reviewed.
            </Text>
          </View>
          <Switch value={registerInMap} onValueChange={setRegisterInMap} />
        </View>
      ) : null}

      <PrimaryButton
        testID="btn-building-continue"
        title="Continue to Entrance Selection"
        onPress={handleNext}
        loading={createBuildingMutation.isPending}
      />
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: {
    padding: spacing.md,
    backgroundColor: colors.background,
    flexGrow: 1,
  },
  row: {
    flexDirection: 'row',
    gap: 12,
  },
  half: {
    flex: 1,
  },
  switchCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: spacing.md,
  },
  switchTextWrap: {
    flex: 1,
    paddingRight: 12,
  },
  switchTitle: {
    fontSize: 14,
    fontWeight: '600',
    color: colors.text,
  },
  switchSub: {
    fontSize: 12,
    color: colors.textMuted,
    marginTop: 2,
  },
});
