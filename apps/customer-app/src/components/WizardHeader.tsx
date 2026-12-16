import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { colors, spacing } from './theme';

interface WizardHeaderProps {
  step: number;
  totalSteps?: number;
  title: string;
  subtitle?: string;
}

export function WizardHeader({ step, totalSteps = 8, title, subtitle }: WizardHeaderProps) {
  return (
    <View style={styles.container}>
      <Text style={styles.step}>
        Step {step} of {totalSteps}
      </Text>
      <Text style={styles.title}>{title}</Text>
      {subtitle ? <Text style={styles.subtitle}>{subtitle}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    marginBottom: spacing.md,
  },
  step: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.primary,
    textTransform: 'uppercase',
    marginBottom: 4,
  },
  title: {
    fontSize: 22,
    fontWeight: '700',
    color: colors.text,
  },
  subtitle: {
    marginTop: 4,
    fontSize: 14,
    color: colors.textMuted,
  },
});
