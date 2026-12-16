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
  useCreateHandoverPointMutation,
  useHandoverPointsForLocationQuery,
} from '../../hooks/useLocatorQueries';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { HandoverPoint, HandoverPointType } from '../../types/api';

const POINT_TYPES: HandoverPointType[] = [
  'SECURITY_CABIN',
  'MAIN_GATE',
  'TOWER_ENTRANCE',
  'DELIVERY_BAY',
  'PICKUP_ZONE',
  'CUSTOMER_PREFERRED',
];

export function HandoverPointSelectionScreen({
  navigation,
}: AppScreenProps<'HandoverPointSelection'>) {
  const draft = useDestinationDraftStore();
  const handoversQuery = useHandoverPointsForLocationQuery(draft.buildingId, draft.coordinate);
  const createHandoverMutation = useCreateHandoverPointMutation();

  const [showAddForm, setShowAddForm] = useState(false);
  const [newName, setNewName] = useState('');
  const [newType, setNewType] = useState<HandoverPointType>('SECURITY_CABIN');
  const [newInstructions, setNewInstructions] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const handleSelect = (point: HandoverPoint) => {
    draft.patchDraft({
      preferredHandoverPointId: point.id,
      selectedHandoverName: point.name,
    });
  };

  const handleCreate = async () => {
    if (!draft.buildingId) {
      setFormError('Link or register a building first to suggest a handover point.');
      return;
    }
    if (newName.trim().length < 2) {
      setFormError('Enter a handover point name.');
      return;
    }
    setFormError(null);
    const created = await createHandoverMutation.mutateAsync({
      buildingId: draft.buildingId,
      name: newName.trim(),
      pointType: newType,
      coordinate: draft.coordinate,
      navigationInstructions: newInstructions.trim() || null,
    });
    handleSelect(created);
    setNewName('');
    setNewInstructions('');
    setShowAddForm(false);
  };

  return (
    <View style={styles.container}>
      <WizardHeader
        step={6}
        title="Preferred Handover Point"
        subtitle="Where should the delivery partner meet you or drop off the order?"
      />

      <LoadingErrorView
        loading={handoversQuery.isLoading}
        error={handoversQuery.error ? (handoversQuery.error as Error).message : null}
        loadingLabel="Loading candidate handover points..."
        onRetry={() => handoversQuery.refetch()}
      />

      <FlatList
        data={handoversQuery.data ?? []}
        keyExtractor={(item) => item.id}
        renderItem={({ item }) => {
          const selected = draft.preferredHandoverPointId === item.id;
          return (
            <Pressable
              testID={`handover-card-${item.id}`}
              style={[styles.card, selected && styles.selectedCard]}
              onPress={() => handleSelect(item)}
            >
              <View style={styles.rowBetween}>
                <Text style={styles.cardTitle}>{item.name}</Text>
                <StatusBadge status={item.verificationStatus} />
              </View>
              <Text style={styles.meta}>
                {item.pointType.replace(/_/g, ' ')}
                {item.distanceMeters != null ? ` • ${item.distanceMeters}m away` : ''}
              </Text>
              {item.navigationInstructions ? (
                <Text style={styles.instructions}>{item.navigationInstructions}</Text>
              ) : null}
            </Pressable>
          );
        }}
        ListEmptyComponent={
          !handoversQuery.isLoading ? (
            <Text style={styles.empty}>No mapped handover points found nearby.</Text>
          ) : null
        }
        ListFooterComponent={
          draft.buildingId ? (
            <View style={styles.addSection}>
              {!showAddForm ? (
                <PrimaryButton
                  title="+ Suggest Preferred Meeting Point"
                  variant="secondary"
                  onPress={() => setShowAddForm(true)}
                />
              ) : (
                <View style={styles.addBox}>
                  <FormField
                    label="Handover Point Name"
                    value={newName}
                    onChangeText={setNewName}
                    placeholder="e.g. Tower B Ground Lobby"
                    error={formError}
                  />
                  <FormField
                    label="Instructions (optional)"
                    value={newInstructions}
                    onChangeText={setNewInstructions}
                    placeholder="e.g. Call on intercom 402 at lobby desk"
                  />
                  <View style={styles.chipRow}>
                    {POINT_TYPES.map((type) => (
                      <Pressable
                        key={type}
                        style={[styles.chip, newType === type && styles.chipSelected]}
                        onPress={() => setNewType(type)}
                      >
                        <Text style={styles.chipText}>{type.replace(/_/g, ' ')}</Text>
                      </Pressable>
                    ))}
                  </View>
                  <PrimaryButton
                    title="Save Handover Point (Unverified)"
                    onPress={handleCreate}
                    loading={createHandoverMutation.isPending}
                  />
                </View>
              )}
            </View>
          ) : null
        }
      />

      <View style={styles.footer}>
        <PrimaryButton
          testID="btn-handover-continue"
          title="Continue to Reference Photo"
          onPress={() => navigation.navigate('PhotoUpload')}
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
  selectedCard: { borderColor: colors.primary, borderWidth: 2, backgroundColor: '#F2F7FF' },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  cardTitle: { fontSize: 15, fontWeight: '700', color: colors.text, flex: 1, marginRight: 8 },
  meta: { marginTop: 4, fontSize: 13, color: colors.textMuted },
  instructions: { marginTop: 6, fontSize: 13, color: colors.text },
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
  chip: { borderWidth: 1, borderColor: colors.border, borderRadius: 14, paddingHorizontal: 10, paddingVertical: 5 },
  chipSelected: { borderColor: colors.primary, backgroundColor: '#EDF5FF' },
  chipText: { fontSize: 11, color: colors.text },
  footer: { paddingTop: spacing.sm },
});
