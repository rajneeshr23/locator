import React, { useMemo, useState } from 'react';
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
  useHandoverRecommendationsQuery,
  useSelectHandoverMutation,
} from '../../hooks/useLocatorQueries';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import {
  HandoverPoint,
  HandoverPointType,
  RankedHandoverCandidate,
  VerificationStatus,
} from '../../types/api';

const POINT_TYPES: HandoverPointType[] = [
  'SECURITY_CABIN',
  'MAIN_GATE',
  'TOWER_ENTRANCE',
  'DELIVERY_BAY',
  'PICKUP_ZONE',
  'CUSTOMER_PREFERRED',
];

interface DisplayCandidate {
  id: string;
  name: string;
  pointType: string;
  verificationStatus: VerificationStatus;
  distanceMeters?: number | null;
  navigationInstructions?: string | null;
  rank?: number;
  score?: number;
  explanation?: string;
  restrictions: string[];
  customerPreferred: boolean;
  isTopRecommended: boolean;
}

export function HandoverPointSelectionScreen({
  navigation,
}: AppScreenProps<'HandoverPointSelection'>) {
  const draft = useDestinationDraftStore();
  const handoversQuery = useHandoverPointsForLocationQuery(draft.buildingId, draft.coordinate);
  const recommendationsQuery = useHandoverRecommendationsQuery({
    buildingId: draft.buildingId,
    destinationId: draft.editingDestinationId,
    coordinate: draft.coordinate,
    customerPreferredPointId: draft.preferredHandoverPointId,
    enabled: Boolean(draft.buildingId || draft.editingDestinationId),
  });
  const createHandoverMutation = useCreateHandoverPointMutation();
  const selectHandoverMutation = useSelectHandoverMutation();

  const [showAddForm, setShowAddForm] = useState(false);
  const [newName, setNewName] = useState('');
  const [newType, setNewType] = useState<HandoverPointType>('SECURITY_CABIN');
  const [newInstructions, setNewInstructions] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const mergedCandidates = useMemo<DisplayCandidate[]>(() => {
    const rec = recommendationsQuery.data;
    if (rec && rec.candidates.length > 0) {
      return rec.candidates.map((c: RankedHandoverCandidate) => ({
        id: c.handoverPointId,
        name: c.name,
        pointType: c.pointType,
        verificationStatus: c.verificationStatus,
        distanceMeters: c.distanceMeters,
        navigationInstructions: c.navigationInstructions,
        rank: c.rank,
        score: c.score,
        explanation: c.explanation,
        restrictions: c.restrictions ?? [],
        customerPreferred: c.customerPreferred,
        isTopRecommended: c.handoverPointId === rec.recommendedHandoverPointId,
      }));
    }

    return (handoversQuery.data ?? []).map((h: HandoverPoint) => ({
      id: h.id,
      name: h.name,
      pointType: h.pointType,
      verificationStatus: h.verificationStatus,
      distanceMeters: h.distanceMeters,
      navigationInstructions: h.navigationInstructions,
      restrictions: [],
      customerPreferred: draft.preferredHandoverPointId === h.id,
      isTopRecommended: false,
    }));
  }, [recommendationsQuery.data, handoversQuery.data, draft.preferredHandoverPointId]);

  const handleSelect = (candidate: DisplayCandidate) => {
    draft.patchDraft({
      preferredHandoverPointId: candidate.id,
      selectedHandoverName: candidate.name,
      selectedHandoverVerificationStatus: candidate.verificationStatus,
      selectedHandoverRecommendationNote: candidate.explanation ?? null,
    });

    if (draft.activeDeliveryId && draft.editingDestinationId) {
      selectHandoverMutation.mutate({
        deliveryId: draft.activeDeliveryId,
        destinationId: draft.editingDestinationId,
        handoverPointId: candidate.id,
        overrideCustomerPreference: Boolean(recommendationsQuery.data?.customerPreferenceOverridden),
        reason: candidate.explanation ?? 'Customer manual handover selection',
      });
    }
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
    handleSelect({
      id: created.id,
      name: created.name,
      pointType: created.pointType,
      verificationStatus: created.verificationStatus,
      distanceMeters: created.distanceMeters,
      navigationInstructions: created.navigationInstructions,
      restrictions: [],
      customerPreferred: true,
      isTopRecommended: false,
    });
    setNewName('');
    setNewInstructions('');
    setShowAddForm(false);
  };

  const recommendation = recommendationsQuery.data;

  return (
    <View style={styles.container}>
      <WizardHeader
        step={6}
        title="Preferred Handover Point"
        subtitle="Ranked handover points combine proximity, verification status, accessibility, and safety rules."
      />

      <LoadingErrorView
        loading={handoversQuery.isLoading || recommendationsQuery.isLoading}
        error={
          handoversQuery.error
            ? (handoversQuery.error as Error).message
            : recommendationsQuery.error
              ? (recommendationsQuery.error as Error).message
              : null
        }
        loadingLabel="Ranking candidate handover points..."
        onRetry={() => {
          handoversQuery.refetch();
          recommendationsQuery.refetch();
        }}
      />

      {recommendation?.customerPreferenceOverridden && recommendation.overrideReason ? (
        <View style={styles.warningBanner} testID="handover-override-banner">
          <Text style={styles.warningTitle}>Preference Advisory</Text>
          <Text style={styles.warningText}>{recommendation.overrideReason}</Text>
        </View>
      ) : null}

      <FlatList
        data={mergedCandidates}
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
                <Text style={styles.cardTitle}>
                  {item.rank ? `#${item.rank} ` : ''}
                  {item.name}
                </Text>
                <StatusBadge status={item.verificationStatus} />
              </View>
              {item.isTopRecommended ? (
                <Text style={styles.recommendedTag} testID="top-recommended-badge">
                  Top Recommended {item.score != null ? `• ${Math.round(item.score * 100)}% fit` : ''}
                </Text>
              ) : null}
              <Text style={styles.meta}>
                {item.pointType.replace(/_/g, ' ')}
                {item.distanceMeters != null ? ` • ${Math.round(item.distanceMeters)}m away` : ''}
              </Text>
              {item.explanation ? (
                <Text style={styles.explanation}>{item.explanation}</Text>
              ) : null}
              {item.restrictions.length > 0 ? (
                <Text style={styles.restrictionText}>
                  Restrictions: {item.restrictions.join(', ')}
                </Text>
              ) : null}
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
          <>
            {recommendation && recommendation.excludedCandidates.length > 0 ? (
              <View style={styles.excludedSection} testID="excluded-handover-section">
                <Text style={styles.excludedHeader}>
                  Excluded Unavailable / Restricted Points ({recommendation.excludedCandidates.length})
                </Text>
                {recommendation.excludedCandidates.map((ex) => (
                  <Text key={ex.handoverPointId} style={styles.excludedItem}>
                    • {ex.name}: {ex.exclusionReason}
                  </Text>
                ))}
              </View>
            ) : null}
            {draft.buildingId ? (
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
            ) : null}
          </>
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
  warningBanner: {
    backgroundColor: '#FEF3C7',
    borderColor: '#D97706',
    borderWidth: 1,
    borderRadius: 10,
    padding: 10,
    marginBottom: spacing.sm,
  },
  warningTitle: { fontSize: 13, fontWeight: '700', color: '#92400E' },
  warningText: { fontSize: 12, color: '#78350F', marginTop: 2 },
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
  recommendedTag: { fontSize: 12, fontWeight: '700', color: colors.primaryDark, marginTop: 4 },
  meta: { marginTop: 4, fontSize: 13, color: colors.textMuted },
  explanation: { marginTop: 4, fontSize: 12, color: '#1E3A8A' },
  restrictionText: { marginTop: 4, fontSize: 12, color: colors.danger },
  instructions: { marginTop: 6, fontSize: 13, color: colors.text },
  empty: { fontSize: 13, color: colors.textMuted, textAlign: 'center', marginVertical: spacing.md },
  excludedSection: {
    backgroundColor: '#FEF2F2',
    borderRadius: 10,
    padding: 10,
    marginVertical: spacing.sm,
  },
  excludedHeader: { fontSize: 12, fontWeight: '700', color: '#991B1B', marginBottom: 4 },
  excludedItem: { fontSize: 12, color: '#7F1D1D' },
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
