import React from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import { PrimaryButton } from './PrimaryButton';
import { colors, spacing } from './theme';

interface LoadingErrorViewProps {
  loading?: boolean;
  error?: string | null;
  loadingLabel?: string;
  onRetry?: () => void;
}

export function LoadingErrorView({
  loading,
  error,
  loadingLabel = 'Loading...',
  onRetry,
}: LoadingErrorViewProps) {
  if (loading) {
    return (
      <View style={styles.center}>
        <ActivityIndicator size="large" color={colors.primary} />
        <Text style={styles.loadingText}>{loadingLabel}</Text>
      </View>
    );
  }

  if (error) {
    return (
      <View style={styles.errorBox}>
        <Text style={styles.errorText}>{error}</Text>
        {onRetry ? (
          <PrimaryButton title="Retry" onPress={onRetry} variant="secondary" />
        ) : null}
      </View>
    );
  }

  return null;
}

const styles = StyleSheet.create({
  center: {
    padding: spacing.lg,
    alignItems: 'center',
  },
  loadingText: {
    marginTop: spacing.sm,
    fontSize: 14,
    color: colors.textMuted,
  },
  errorBox: {
    backgroundColor: colors.dangerBg,
    borderRadius: 10,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.danger,
    marginBottom: spacing.md,
  },
  errorText: {
    color: colors.danger,
    fontSize: 14,
    marginBottom: spacing.sm,
  },
});
