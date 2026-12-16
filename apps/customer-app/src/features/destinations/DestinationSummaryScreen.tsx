import React, { useState } from 'react';
import { Image, ScrollView, StyleSheet, Text, View } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { StatusBadge } from '../../components/StatusBadge';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { useSaveDestinationMutation } from '../../hooks/useLocatorQueries';
import { ApiClientError } from '../../services/apiClient';
import { mediaService } from '../../services/mediaContract';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { Destination, MediaMetadataResponse } from '../../types/api';

export function DestinationSummaryScreen({ navigation }: AppScreenProps<'DestinationSummary'>) {
  const draft = useDestinationDraftStore();
  const saveMutation = useSaveDestinationMutation();
  const [savedDestination, setSavedDestination] = useState<Destination | null>(null);
  const [uploadedMedia, setUploadedMedia] = useState<MediaMetadataResponse | null>(
    draft.stagedPhoto?.uploadedMetadata ?? null,
  );
  const [uploadingMedia, setUploadingMedia] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);

  const uploadStagedPhotoForDestination = async (destinationId: string) => {
    if (!draft.stagedPhoto || draft.stagedPhoto.uploadStatus === 'UPLOADED') {
      return;
    }
    setUploadingMedia(true);
    draft.patchDraft({
      stagedPhoto: {
        ...draft.stagedPhoto,
        uploadStatus: 'UPLOADING',
        errorMessage: undefined,
      },
    });
    try {
      const metadata = await mediaService.uploadReferencePhoto(draft.stagedPhoto, {
        category:
          draft.stagedPhoto.category ??
          (draft.preferredHandoverPointId ? 'HANDOVER_POINT' : 'ENTRANCE'),
        destinationId,
        entranceId: draft.preferredEntranceId,
        handoverPointId: draft.preferredHandoverPointId,
      });
      setUploadedMedia(metadata);
      draft.patchDraft({
        stagedPhoto: {
          ...draft.stagedPhoto,
          uploadStatus: 'UPLOADED',
          mediaId: metadata.id,
          uploadedMetadata: metadata,
        },
      });
    } catch (err) {
      const message =
        err instanceof ApiClientError || err instanceof Error
          ? err.message
          : 'Destination saved, but photo upload failed. Please retry.';
      draft.patchDraft({
        stagedPhoto: {
          ...draft.stagedPhoto,
          uploadStatus: 'FAILED',
          errorMessage: message,
        },
      });
      throw new Error(message);
    } finally {
      setUploadingMedia(false);
    }
  };

  const handleSave = async () => {
    setSaveError(null);
    try {
      let destinationResult = savedDestination;
      if (!destinationResult) {
        destinationResult = await saveMutation.mutateAsync({
          id: draft.editingDestinationId,
          payload: {
            name: draft.name,
            address: draft.address,
            buildingId: draft.buildingId,
            buildingName: draft.buildingName || null,
            tower: draft.tower || null,
            floor: draft.floor || null,
            flatNumber: draft.flatNumber || null,
            landmarkNotes: draft.landmarkNotes || null,
            coordinate: draft.coordinate,
            preferredEntranceId: draft.preferredEntranceId,
            preferredHandoverPointId: draft.preferredHandoverPointId,
          },
        });
        setSavedDestination(destinationResult);
        draft.patchDraft({ editingDestinationId: destinationResult.id });
      }

      if (draft.stagedPhoto && draft.stagedPhoto.uploadStatus !== 'UPLOADED') {
        await uploadStagedPhotoForDestination(destinationResult.id);
      }
    } catch (err) {
      if (err instanceof ApiClientError || err instanceof Error) {
        setSaveError(err.message);
      } else {
        setSaveError('Failed to save destination. Check your connection and try again.');
      }
    }
  };

  const handleDone = () => {
    draft.resetDraft();
    navigation.popToTop();
  };

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <WizardHeader
        step={8}
        title={savedDestination ? 'Destination Saved' : 'Review & Save Destination'}
        subtitle={
          savedDestination
            ? 'Your destination is stored and ready for simulated delivery assignments.'
            : 'Verify your entrance, handover point, and coordinates before saving.'
        }
      />

      <LoadingErrorView error={saveError} />

      {savedDestination ? (
        <View style={styles.successCard} testID="saved-destination-card">
          <View style={styles.rowBetween}>
            <Text style={styles.cardTitle}>{savedDestination.name}</Text>
            <StatusBadge status={savedDestination.verificationStatus} />
          </View>
          <Text style={styles.value}>ID: {savedDestination.id}</Text>
          <Text style={styles.value}>{savedDestination.address}</Text>
        </View>
      ) : null}

      <View style={styles.summaryCard}>
        <SummaryRow label="Label" value={draft.name || '—'} />
        <SummaryRow label="Address" value={draft.address || '—'} />
        <SummaryRow label="Building" value={draft.buildingName || 'Not specified'} />
        <SummaryRow
          label="Tower / Floor / Flat"
          value={
            [draft.tower, draft.floor, draft.flatNumber].filter(Boolean).join(' • ') ||
            'Not specified'
          }
        />
        <SummaryRow
          label="Coordinates"
          value={`${draft.coordinate.latitude.toFixed(6)}, ${draft.coordinate.longitude.toFixed(6)}`}
        />
        <SummaryRow
          label="Preferred Entrance"
          value={draft.selectedEntranceName ?? draft.preferredEntranceId ?? 'Not selected'}
        />
        <SummaryRow
          label="Handover Point"
          value={
            (draft.selectedHandoverName ?? draft.preferredHandoverPointId ?? 'Not selected') +
            (draft.selectedHandoverVerificationStatus ? ` (${draft.selectedHandoverVerificationStatus})` : '')
          }
        />
        {draft.selectedHandoverRecommendationNote ? (
          <SummaryRow label="Handover Rationale" value={draft.selectedHandoverRecommendationNote} />
        ) : null}
        <SummaryRow label="Landmark Notes" value={draft.landmarkNotes || 'None'} />
      </View>

      {draft.stagedPhoto ? (
        <View style={styles.photoBox} testID="summary-photo-card">
          <Text style={styles.photoTitle}>
            {uploadedMedia ? 'Confirmed Reference Photograph' : 'Staged Reference Photograph'}
          </Text>
          <Image source={{ uri: draft.stagedPhoto.uri }} style={styles.photoThumb} />
          <Text style={styles.photoMeta} testID="summary-photo-status">
            {draft.stagedPhoto.fileName} ({draft.stagedPhoto.uploadStatus})
          </Text>
          {uploadedMedia ? (
            <Text style={styles.photoMeta} testID="summary-uploaded-media-id">
              Media ID: {uploadedMedia.id} • SHA-256: {uploadedMedia.sha256Checksum?.slice(0, 12) ?? 'pending'}
            </Text>
          ) : null}
        </View>
      ) : null}

      {!savedDestination ? (
        <View style={styles.actions}>
          <PrimaryButton
            testID="btn-save-destination"
            title={
              draft.stagedPhoto
                ? draft.editingDestinationId
                  ? 'Update Destination & Upload Photo'
                  : 'Save Destination & Upload Photo'
                : draft.editingDestinationId
                  ? 'Update Destination'
                  : 'Save Destination'
            }
            onPress={handleSave}
            loading={saveMutation.isPending || uploadingMedia}
          />
          <View style={styles.spacer} />
          <PrimaryButton
            title="Edit Details"
            variant="secondary"
            onPress={() => navigation.navigate('AddressDetails')}
          />
        </View>
      ) : draft.stagedPhoto && draft.stagedPhoto.uploadStatus !== 'UPLOADED' ? (
        <View style={styles.actions}>
          <PrimaryButton
            testID="btn-retry-photo-upload"
            title="Retry Photo Upload"
            onPress={handleSave}
            loading={uploadingMedia}
          />
          <View style={styles.spacer} />
          <PrimaryButton
            testID="btn-finish-home"
            title="Skip & Back to Customer Home"
            variant="secondary"
            onPress={handleDone}
          />
        </View>
      ) : (
        <PrimaryButton
          testID="btn-finish-home"
          title="Back to Customer Home"
          onPress={handleDone}
        />
      )}
    </ScrollView>
  );
}

function SummaryRow({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.row}>
      <Text style={styles.label}>{label}</Text>
      <Text style={styles.value}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { padding: spacing.md, backgroundColor: colors.background, flexGrow: 1 },
  successCard: {
    backgroundColor: colors.successBg,
    borderColor: colors.success,
    borderWidth: 1,
    borderRadius: 12,
    padding: spacing.md,
    marginBottom: spacing.md,
  },
  rowBetween: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', marginBottom: 6 },
  cardTitle: { fontSize: 16, fontWeight: '700', color: colors.text },
  summaryCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.md,
  },
  row: { marginBottom: 10 },
  label: { fontSize: 12, fontWeight: '700', color: colors.textMuted, textTransform: 'uppercase' },
  value: { fontSize: 14, color: colors.text, marginTop: 2 },
  photoBox: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.md,
  },
  photoTitle: { fontSize: 13, fontWeight: '700', color: colors.text, marginBottom: 8 },
  photoThumb: { width: '100%', height: 140, borderRadius: 8, marginBottom: 6 },
  photoMeta: { fontSize: 12, color: colors.textMuted },
  actions: { marginTop: spacing.sm },
  spacer: { height: spacing.sm },
});
