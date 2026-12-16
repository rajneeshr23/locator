import React, { useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { StatusBadge } from '../../components/StatusBadge';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { useSearchBuildingsQuery } from '../../hooks/useLocatorQueries';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { Building } from '../../types/api';

export function DestinationSearchScreen({ navigation }: AppScreenProps<'DestinationSearch'>) {
  const [searchText, setSearchText] = useState('');
  const patchDraft = useDestinationDraftStore((s) => s.patchDraft);

  const buildingsQuery = useSearchBuildingsQuery(searchText);

  const handleSelectBuilding = (building: Building) => {
    patchDraft({
      buildingId: building.id,
      buildingName: building.name,
      address: building.address,
      coordinate: { ...building.centroid, accuracyMeters: 10 },
      hasMultipleGates: building.category === 'APARTMENT_COMPLEX' || building.category === 'RAILWAY_STATION',
    });
    navigation.navigate('MapPinSelection');
  };

  const handleManualLocation = () => {
    patchDraft({
      buildingId: null,
      buildingName: searchText.trim(),
    });
    navigation.navigate('MapPinSelection');
  };

  return (
    <View style={styles.container}>
      <WizardHeader
        step={1}
        title="Find Your Building or Area"
        subtitle="Search mapped apartment societies, malls, or stations, or place a custom pin."
      />

      <FormField
        testID="input-building-search"
        label="Search Society, Building, or Station"
        value={searchText}
        onChangeText={setSearchText}
        placeholder="e.g. Green Residency or Majestic"
      />

      <LoadingErrorView
        loading={buildingsQuery.isLoading}
        error={buildingsQuery.error ? (buildingsQuery.error as Error).message : null}
        loadingLabel="Searching mapped locations..."
        onRetry={() => buildingsQuery.refetch()}
      />

      <FlatList
        data={buildingsQuery.data?.items ?? []}
        keyExtractor={(item) => item.id}
        renderItem={({ item }) => (
          <Pressable
            style={styles.resultCard}
            onPress={() => handleSelectBuilding(item)}
            testID={`building-option-${item.id}`}
          >
            <View style={styles.rowBetween}>
              <Text style={styles.name}>{item.name}</Text>
              <StatusBadge status={item.verificationStatus} />
            </View>
            <Text style={styles.category}>{item.category.replace('_', ' ')}</Text>
            <Text style={styles.address}>{item.address}</Text>
          </Pressable>
        )}
        ListEmptyComponent={
          !buildingsQuery.isLoading ? (
            <Text style={styles.noMatch}>No mapped buildings matched your search yet.</Text>
          ) : null
        }
      />

      <View style={styles.footer}>
        <PrimaryButton
          testID="btn-manual-pin"
          title="Place Pin Manually on Map"
          variant="secondary"
          onPress={handleManualLocation}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.background,
    padding: spacing.md,
  },
  resultCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.sm,
  },
  rowBetween: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  name: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.text,
    flex: 1,
    marginRight: 8,
  },
  category: {
    fontSize: 12,
    color: colors.primary,
    fontWeight: '600',
    marginTop: 2,
  },
  address: {
    fontSize: 13,
    color: colors.textMuted,
    marginTop: 4,
  },
  noMatch: {
    fontSize: 13,
    color: colors.textMuted,
    textAlign: 'center',
    marginVertical: spacing.md,
  },
  footer: {
    paddingTop: spacing.sm,
  },
});
