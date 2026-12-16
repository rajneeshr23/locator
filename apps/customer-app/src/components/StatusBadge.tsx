import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { VerificationStatus } from '../types/api';
import { colors } from './theme';

interface StatusBadgeProps {
  status: VerificationStatus;
}

export function StatusBadge({ status }: StatusBadgeProps) {
  const palette = getPalette(status);
  return (
    <View style={[styles.badge, { backgroundColor: palette.bg }]}>
      <Text style={[styles.text, { color: palette.fg }]}>{status.replace('_', ' ')}</Text>
    </View>
  );
}

function getPalette(status: VerificationStatus): { bg: string; fg: string } {
  switch (status) {
    case 'VERIFIED':
      return { bg: colors.successBg, fg: colors.success };
    case 'PENDING_REVIEW':
      return { bg: colors.warningBg, fg: colors.warning };
    case 'REJECTED':
      return { bg: colors.dangerBg, fg: colors.danger };
    default:
      return { bg: colors.neutralBg, fg: colors.textMuted };
  }
}

const styles = StyleSheet.create({
  badge: {
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 6,
    alignSelf: 'flex-start',
  },
  text: {
    fontSize: 11,
    fontWeight: '700',
  },
});
