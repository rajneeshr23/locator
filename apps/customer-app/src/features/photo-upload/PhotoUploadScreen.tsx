import React, { useState } from 'react';
import { Image, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Asset, ImagePickerResponse, launchCamera, launchImageLibrary } from 'react-native-image-picker';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { PrimaryButton } from '../../components/PrimaryButton';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { mediaService } from '../../services/mediaContract';
import { ApiClientError } from '../../services/apiClient';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { LocalReferencePhoto, MediaCategory } from '../../types/api';

const MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024;
const ALLOWED_TYPES = new Set(['image/jpeg', 'image/jpg', 'image/png', 'image/webp']);
const PHOTO_CATEGORIES: Array<{ label: string; value: MediaCategory }> = [
  { label: 'Entrance', value: 'ENTRANCE' },
  { label: 'Handover Point', value: 'HANDOVER_POINT' },
  { label: 'Landmark', value: 'LANDMARK' },
];

function normalizeMimeType(raw?: string): LocalReferencePhoto['mimeType'] | null {
  if (!raw) return null;
  const lower = raw.toLowerCase();
  if (lower === 'image/jpg' || lower === 'image/jpeg') return 'image/jpeg';
  if (lower === 'image/png') return 'image/png';
  if (lower === 'image/webp') return 'image/webp';
  return null;
}

export function PhotoUploadScreen({ navigation }: AppScreenProps<'PhotoUpload'>) {
  const {
    editingDestinationId,
    preferredEntranceId,
    preferredHandoverPointId,
    stagedPhoto,
    patchDraft,
  } = useDestinationDraftStore();
  const [caption, setCaption] = useState(stagedPhoto?.caption ?? '');
  const [category, setCategory] = useState<MediaCategory>(stagedPhoto?.category ?? 'ENTRANCE');
  const [photoError, setPhotoError] = useState<string | null>(null);
  const [uploadingNow, setUploadingNow] = useState(false);

  const handlePickerResult = (response: ImagePickerResponse) => {
    if (response.didCancel) {
      return;
    }
    if (response.errorMessage) {
      setPhotoError(response.errorMessage);
      return;
    }
    const asset: Asset | undefined = response.assets?.[0];
    if (!asset?.uri) {
      setPhotoError('No image selected.');
      return;
    }
    if (asset.type && !ALLOWED_TYPES.has(asset.type.toLowerCase())) {
      setPhotoError('Only JPEG, PNG, and WebP photographs are supported.');
      return;
    }
    const sizeBytes = asset.fileSize ?? 0;
    if (sizeBytes > MAX_FILE_SIZE_BYTES) {
      setPhotoError('Image exceeds the 10 MB maximum upload limit.');
      return;
    }

    const mimeType = normalizeMimeType(asset.type) ?? 'image/jpeg';
    setPhotoError(null);
    patchDraft({
      stagedPhoto: {
        uri: asset.uri,
        fileName: asset.fileName ?? `entrance-${Date.now()}.jpg`,
        mimeType,
        fileSizeBytes: sizeBytes,
        width: asset.width,
        height: asset.height,
        caption: caption.trim() || undefined,
        category,
        uploadStatus: 'LOCAL_STAGED',
      },
    });
  };

  const handleCamera = async () => {
    const res = await launchCamera({ mediaType: 'photo', quality: 0.8, saveToPhotos: false });
    handlePickerResult(res);
  };

  const handleLibrary = async () => {
    const res = await launchImageLibrary({ mediaType: 'photo', quality: 0.8, selectionLimit: 1 });
    handlePickerResult(res);
  };

  const handleRemove = () => {
    setPhotoError(null);
    patchDraft({ stagedPhoto: null });
  };

  const handleUploadNow = async () => {
    if (!stagedPhoto || !editingDestinationId) {
      return;
    }
    setPhotoError(null);
    setUploadingNow(true);
    const updatedPhoto: LocalReferencePhoto = {
      ...stagedPhoto,
      caption: caption.trim() || undefined,
      category,
      uploadStatus: 'UPLOADING',
      errorMessage: undefined,
    };
    patchDraft({ stagedPhoto: updatedPhoto });

    try {
      const metadata = await mediaService.uploadReferencePhoto(updatedPhoto, {
        category,
        destinationId: editingDestinationId,
        entranceId: preferredEntranceId,
        handoverPointId: preferredHandoverPointId,
      });
      patchDraft({
        stagedPhoto: {
          ...updatedPhoto,
          uploadStatus: 'UPLOADED',
          mediaId: metadata.id,
          uploadedMetadata: metadata,
        },
      });
    } catch (err) {
      const message =
        err instanceof ApiClientError || err instanceof Error
          ? err.message
          : 'Failed to upload photo to Media Service.';
      setPhotoError(message);
      patchDraft({
        stagedPhoto: {
          ...updatedPhoto,
          uploadStatus: 'FAILED',
          errorMessage: message,
        },
      });
    } finally {
      setUploadingNow(false);
    }
  };

  const handleContinue = () => {
    if (stagedPhoto) {
      patchDraft({
        stagedPhoto: {
          ...stagedPhoto,
          caption: caption.trim() || undefined,
          category,
        },
      });
    }
    navigation.navigate('DestinationSummary');
  };

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <WizardHeader
        step={7}
        title="Reference Photograph (Optional)"
        subtitle="Add a clear photo of your gate, entrance, or handover point for delivery navigation."
      />

      <View style={styles.privacyNotice}>
        <Text style={styles.privacyText}>
          Privacy tip: Capture the gate, signboard, or entrance path only. Avoid capturing faces or vehicle license plates.
        </Text>
      </View>

      {photoError ? (
        <View style={styles.errorBanner}>
          <Text style={styles.errorText}>{photoError}</Text>
        </View>
      ) : null}

      {stagedPhoto ? (
        <View style={styles.previewCard} testID="photo-preview-card">
          <Image
            testID="staged-photo-preview"
            source={{ uri: stagedPhoto.uri }}
            style={styles.previewImage}
            resizeMode="cover"
          />
          <Text style={styles.metaText}>
            {stagedPhoto.fileName} • {stagedPhoto.mimeType} •{' '}
            {Math.max(1, Math.round(stagedPhoto.fileSizeBytes / 1024))} KB
          </Text>
          <Text style={styles.statusText} testID="photo-upload-status">
            {stagedPhoto.uploadStatus === 'UPLOADED' && stagedPhoto.mediaId
              ? `Uploaded & confirmed (${stagedPhoto.mediaId})`
              : stagedPhoto.uploadStatus === 'UPLOADING'
                ? 'Uploading via signed MinIO URL...'
                : stagedPhoto.uploadStatus === 'FAILED'
                  ? `Upload failed: ${stagedPhoto.errorMessage ?? 'Please retry'}`
                  : editingDestinationId
                    ? 'Ready to upload now or when you save destination.'
                    : 'Ready — will upload to Media Service automatically when you save destination.'}
          </Text>
          <View style={styles.categoryRow}>
            {PHOTO_CATEGORIES.map((item) => {
              const selected = category === item.value;
              return (
                <Pressable
                  key={item.value}
                  style={[styles.categoryChip, selected && styles.categoryChipActive]}
                  onPress={() => setCategory(item.value)}
                >
                  <Text style={[styles.categoryText, selected && styles.categoryTextActive]}>
                    {item.label}
                  </Text>
                </Pressable>
              );
            })}
          </View>
          <FormField
            label="Photo Note (optional)"
            value={caption}
            onChangeText={setCaption}
            placeholder="e.g. Blue Gate 2 signboard beside security cabin"
          />
          {editingDestinationId && stagedPhoto.uploadStatus !== 'UPLOADED' ? (
            <>
              <PrimaryButton
                testID="btn-upload-photo-now"
                title="Upload Photo Now"
                onPress={handleUploadNow}
                loading={uploadingNow}
              />
              <View style={styles.spacer} />
            </>
          ) : null}
          <PrimaryButton title="Remove Photo" variant="danger" onPress={handleRemove} />
        </View>
      ) : (
        <View style={styles.pickerActions}>
          <PrimaryButton
            testID="btn-take-photo"
            title="Take Entrance Photo"
            onPress={handleCamera}
          />
          <View style={styles.spacer} />
          <PrimaryButton
            testID="btn-pick-photo"
            title="Choose from Gallery"
            variant="secondary"
            onPress={handleLibrary}
          />
        </View>
      )}

      <View style={styles.footer}>
        <PrimaryButton
          testID="btn-photo-continue"
          title={stagedPhoto ? 'Review Destination Summary' : 'Skip Photo & Review Summary'}
          onPress={handleContinue}
        />
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: spacing.md, backgroundColor: colors.background, flexGrow: 1 },
  privacyNotice: {
    backgroundColor: '#EDF5FF',
    borderRadius: 10,
    padding: 12,
    marginBottom: spacing.md,
  },
  privacyText: { fontSize: 13, color: colors.primaryDark },
  errorBanner: {
    backgroundColor: colors.dangerBg,
    borderWidth: 1,
    borderColor: colors.danger,
    borderRadius: 8,
    padding: 10,
    marginBottom: spacing.md,
  },
  errorText: { color: colors.danger, fontSize: 13 },
  previewCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.md,
  },
  previewImage: {
    width: '100%',
    height: 220,
    borderRadius: 10,
    marginBottom: spacing.sm,
    backgroundColor: colors.neutralBg,
  },
  metaText: { fontSize: 13, fontWeight: '600', color: colors.text },
  statusText: { fontSize: 12, color: colors.textMuted, marginTop: 2, marginBottom: spacing.sm },
  categoryRow: { flexDirection: 'row', gap: 8, marginBottom: spacing.md, flexWrap: 'wrap' },
  categoryChip: {
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: 999,
    paddingHorizontal: 12,
    paddingVertical: 6,
    backgroundColor: colors.neutralBg,
  },
  categoryChipActive: {
    borderColor: colors.primary,
    backgroundColor: '#EDF5FF',
  },
  categoryText: { fontSize: 12, fontWeight: '600', color: colors.textMuted },
  categoryTextActive: { color: colors.primaryDark },
  pickerActions: { marginVertical: spacing.md },
  spacer: { height: spacing.sm },
  footer: { marginTop: 'auto', paddingTop: spacing.md },
});
