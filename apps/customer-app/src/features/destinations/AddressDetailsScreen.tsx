import React, { useState } from 'react';
import { ScrollView, StyleSheet } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { FormField } from '../../components/FormField';
import { PrimaryButton } from '../../components/PrimaryButton';
import { WizardHeader } from '../../components/WizardHeader';
import { colors, spacing } from '../../components/theme';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { validateAddressForm } from '../../utils/validation';

export function AddressDetailsScreen({ navigation }: AppScreenProps<'AddressDetails'>) {
  const draft = useDestinationDraftStore();
  const [name, setName] = useState(draft.name);
  const [address, setAddress] = useState(draft.address);
  const [landmarkNotes, setLandmarkNotes] = useState(draft.landmarkNotes);
  const [errors, setErrors] = useState<{ nameError: string | null; addressError: string | null }>({
    nameError: null,
    addressError: null,
  });

  const handleNext = () => {
    const validation = validateAddressForm(name, address);
    setErrors(validation);
    if (validation.nameError || validation.addressError) {
      return;
    }

    draft.patchDraft({
      name: name.trim(),
      address: address.trim(),
      landmarkNotes: landmarkNotes.trim(),
    });
    navigation.navigate('BuildingTower');
  };

  return (
    <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
      <WizardHeader
        step={3}
        title="Address & Landmark Details"
        subtitle="Describe how a delivery partner should identify this stop."
      />

      <FormField
        testID="input-dest-name"
        label="Location Label"
        value={name}
        onChangeText={setName}
        placeholder="e.g. Home, Parents House, Studio"
        error={errors.nameError}
      />

      <FormField
        testID="input-dest-address"
        label="Full Street / Society Address"
        value={address}
        onChangeText={setAddress}
        placeholder="e.g. 100 Feet Road, Indiranagar, Bengaluru"
        multiline
        numberOfLines={3}
        error={errors.addressError}
      />

      <FormField
        testID="input-landmark-notes"
        label="Nearby Landmark or Delivery Note (optional)"
        value={landmarkNotes}
        onChangeText={setLandmarkNotes}
        placeholder="e.g. Opposite blue medical store, look for Gate 2 signboard"
        multiline
        numberOfLines={2}
      />

      <PrimaryButton
        testID="btn-address-continue"
        title="Continue to Building & Tower"
        onPress={handleNext}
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
});
