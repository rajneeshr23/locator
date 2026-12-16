import React, { useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { StatusBadge } from '../../components/StatusBadge';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import {
  useCreateEntranceMutation,
  useEntrancesForLocationQuery,
} from '../../hooks/useLocatorQueries';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { Entrance, EntranceType } from '../../types/api';

const ENTRANCE_TYPES: EntranceType[] = [
  'MAIN_GATE',
  'DELIVERY_ENTRANCE',
  'PEDESTRIAN_GATE',
  'TOWER_ENTRANCE',
  'SECURITY_CABIN',
];

export function EntranceSelectionScreen({ navigation }: AppScreenProps<'EntranceSelection'>) {
  const draft = useDestinationDraftStore();
  const entrancesQuery = useEntrancesForLocationQuery(draft.buildingId, draft.coordinate);
  const createEntranceMutation = useCreateEntranceMutation();

  const [showAddForm, setShowAddForm] = useState(false);
  const [newGateName, setNewGateName] = useState('');
  const [newGateType, setNewGateType] = useState<EntranceType>('DELIVERY_ENTRANCE');
  const [formError, setFormError] = useState<string | null>(null);

  const handleSelectEntrance = (entrance: Entrance) => {
    draft.patchDraft({
      preferredEntranceId: entrance.id,
      selectedEntranceName: entrance.name,
    });
  };

  const handleAddEntrance = async () => {
    if (!draft.buildingId) {
      setFormError('Link or register a building first to add a new entrance.');
      return;
    }
    if (newGateName.trim().length < 2) {
      setFormError('Enter an entrance or gate name (at least 2 characters).');
      return;
    }
    setFormError(null);
    const created = await createEntranceMutation.mutateAsync({
      buildingId: draft.buildingId,
      name: newGateName.trim(),
      entranceType: newGateType,
      coordinate: draft.coordinate,
    });
    handleSelectEntrance(created);
    setNewGateName('');
    setShowAddForm(false);
  };

  return (
    <View style={styles.container}>
      <WizardHeader
        step={5}
        title="Select Delivery Entrance"
        subtitle="Is there a specific gate or entrance the delivery partner should use?"
      />

      <LoadingErrorView
        loading={entrancesQuery.isLoading}
        error={entrancesQuery.error ? (entrancesQuery.error as Error).message : null}
        loadingLabel="Fetching verified and nearby entrances..."
        onRetry={() => entrancesQuery.refetch()}
      />

      <FlatList
        data={entrancesQuery.data ?? []}
        keyExtractor={(item) => item.id}
        renderItem={({ item }) => {
          const selected = draft.preferredEntranceId === item.id;
          return (
            <Pressable
              testID={`entrance-card-${item.id}`}
              style={[styles.card, selected && styles.selectedCard]}
              onPress={() => handleSelectEntrance(item)}
            >
              <View style={styles.rowBetween}>
                <Text style={styles.cardTitle}>{item.name}</Text>
                <StatusBadge status={item.verificationStatus} />
              </View>
              <Text style={styles.meta}>
                {item.entranceType.replace(/_/g, ' ')}
                {item.distanceMeters != null ? ` • ${item.distanceMeters}m away` : ''}
              </Text>
              <Text style={styles.confidence}>
                Confidence: {Math.round(item.confidenceScore * 100)}%
              </Text>
            </Pressable>
          );
        }}
        ListEmptyComponent={
          !entrancesQuery.isLoading ? (
            <Text style={styles.empty}>
              No mapped entrances found within 500m. You can continue or add one below.
            </Text>
          ) : null
        }
        ListFooterComponent={
          draft.buildingId ? (
            <View style={styles.addSection}>
              {!showAddForm ? (
                <PrimaryButton
                  title="+ Suggest Missing Entrance"
                  variant="secondary"
                  onPress={() => setShowAddForm(true)}
                />
              ) : (
                <View style={styles.addBox}>
                  <FormField
                    label="New Entrance / Gate Name"
                    value={newGateName}
                    onChangeText={setNewGateName}
                    placeholder="e.g. Gate 2 - Two-Wheeler Entry"
                    error={formError}
                  />
                  <View style={styles.chipRow}>
                    {ENTRANCE_TYPES.map((type) => (
                      <Pressable
                        key={type}
                        style={[styles.chip, newGateType === type && styles.chipSelected]}
                        onPress={() => setNewGateType(type)}
                      >
                        <Text style={styles.chipText}>{type.replace(/_/g, ' ')}</Text>
                      </Pressable>
                    ))}
                  </View>
                  <PrimaryButton
                    title="Save Entrance (Unverified)"
                    onPress={handleAddEntrance}
                    loading={createEntranceMutation.isPending}
                  />
                </View>
              )}
            </View>
          ) : null
        }
      />

      <View style={styles.footer}>
        <PrimaryButton
          testID="btn-entrance-continue"
          title={
            draft.preferredEntranceId
              ? 'Continue to Handover Point'
              : 'Skip & Continue to Handover Point'
          }
          onPress={() => navigation.navigate('HandoverPointSelection')}
        />
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: colors.background, padding: spacing.md },
  card: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.sm,
  },
  selectedCard: {
    borderColor: colors.primary,
    borderWidth: 2,
    backgroundColor: '#F2F7FF',
  },
  rowBetween: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  cardTitle: { fontSize: 15, fontWeight: '700', color: colors.text, flex: 1, marginRight: 8 },
  meta: { marginTop: 4, fontSize: 13, color: colors.textMuted },
  confidence: { marginTop: 2, fontSize: 12, color: colors.primary },
  empty: { fontSize: 13, color: colors.textMuted, textAlign: 'center', marginVertical: spacing.md },
  addSection: { marginVertical: spacing.sm },
  addBox: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
  },
  chipRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginBottom: spacing.md },
  chip: {
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 14,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  chipSelected: { borderColor: colors.primary, backgroundColor: '#EDF5FF' },
  chipText: { fontSize: 11, color: colors.text },
  footer: { paddingTop: spacing.sm },
});
