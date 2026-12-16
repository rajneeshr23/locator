import React, { useState } from 'react';
import {
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useMutation } from '@tanstack/react-query';
import { FormField } from '../../components/FormField';
import { PrimaryButton } from '../../components/PrimaryButton';
import { colors, spacing } from '../../components/theme';
import { ApiClientError } from '../../services/apiClient';
import { authApi } from '../../services/authApi';
import { useAuthStore } from '../../store/authStore';
import { validateEmail, validatePassword } from '../../utils/validation';

const SUPPORTED_LANGUAGES = [
  { code: 'en', label: 'English' },
  { code: 'hi', label: 'Hindi' },
  { code: 'kn', label: 'Kannada' },
  { code: 'ta', label: 'Tamil' },
  { code: 'te', label: 'Telugu' },
  { code: 'mr', label: 'Marathi' },
];

export function AuthScreen() {
  const setSession = useAuthStore((s) => s.setSession);
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('');
  const [preferredLanguage, setPreferredLanguage] = useState('en');
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string | null>>({});

  const isRegister = mode === 'register';

  const authMutation = useMutation({
    mutationFn: async () => {
      if (isRegister) {
        return authApi.register({
          name: name.trim(),
          email: email.trim(),
          phone: phone.trim() || undefined,
          password,
          role: 'CUSTOMER',
          preferredLanguage,
        });
      }
      return authApi.login({
        email: email.trim(),
        password,
      });
    },
    onSuccess: async (auth) => {
      await setSession(auth);
    },
    onError: (err) => {
      if (err instanceof ApiClientError) {
        setFormError(err.message);
      } else {
        setFormError('Unable to reach Locator server. Check your network and gateway URL.');
      }
    },
  });

  const handleSubmit = () => {
    setFormError(null);
    const nextErrors: Record<string, string | null> = {
      email: validateEmail(email),
      password: validatePassword(password, isRegister),
      name: isRegister && name.trim().length < 2 ? 'Full name must be at least 2 characters' : null,
    };
    setFieldErrors(nextErrors);

    if (Object.values(nextErrors).some(Boolean)) {
      return;
    }
    authMutation.mutate();
  };

  return (
    <KeyboardAvoidingView
      style={styles.flex}
      behavior={Platform.OS === 'ios' ? 'padding' : undefined}
    >
      <ScrollView contentContainerStyle={styles.container} keyboardShouldPersistTaps="handled">
        <Text style={styles.brand}>Locator</Text>
        <Text style={styles.tagline}>
          Navigate to your exact building entrance and preferred handover point.
        </Text>

        <View style={styles.toggleRow}>
          <Pressable
            testID="tab-login"
            style={[styles.tab, !isRegister && styles.activeTab]}
            onPress={() => {
              setMode('login');
              setFormError(null);
              setFieldErrors({});
            }}
          >
            <Text style={[styles.tabText, !isRegister && styles.activeTabText]}>Sign In</Text>
          </Pressable>
          <Pressable
            testID="tab-register"
            style={[styles.tab, isRegister && styles.activeTab]}
            onPress={() => {
              setMode('register');
              setFormError(null);
              setFieldErrors({});
            }}
          >
            <Text style={[styles.tabText, isRegister && styles.activeTabText]}>Create Account</Text>
          </Pressable>
        </View>

        {formError ? (
          <View style={styles.errorBanner} testID="auth-error-banner">
            <Text style={styles.errorBannerText}>{formError}</Text>
          </View>
        ) : null}

        {isRegister ? (
          <FormField
            testID="input-name"
            label="Full Name"
            value={name}
            onChangeText={setName}
            placeholder="e.g. Priya Sharma"
            error={fieldErrors.name}
          />
        ) : null}

        <FormField
          testID="input-email"
          label="Email Address"
          value={email}
          onChangeText={setEmail}
          autoCapitalize="none"
          keyboardType="email-address"
          placeholder="you@example.com"
          error={fieldErrors.email}
        />

        {isRegister ? (
          <FormField
            testID="input-phone"
            label="Phone (optional)"
            value={phone}
            onChangeText={setPhone}
            keyboardType="phone-pad"
            placeholder="+91 9876543210"
          />
        ) : null}

        <FormField
          testID="input-password"
          label="Password"
          value={password}
          onChangeText={setPassword}
          secureTextEntry
          placeholder={isRegister ? 'Minimum 8 characters' : 'Enter your password'}
          error={fieldErrors.password}
        />

        {isRegister ? (
          <View style={styles.langSection}>
            <Text style={styles.langLabel}>Preferred Language</Text>
            <View style={styles.langRow}>
              {SUPPORTED_LANGUAGES.map((lang) => {
                const selected = preferredLanguage === lang.code;
                return (
                  <Pressable
                    key={lang.code}
                    style={[styles.langChip, selected && styles.langChipSelected]}
                    onPress={() => setPreferredLanguage(lang.code)}
                  >
                    <Text style={[styles.langText, selected && styles.langTextSelected]}>
                      {lang.label}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
          </View>
        ) : null}

        <PrimaryButton
          testID="btn-auth-submit"
          title={isRegister ? 'Create Customer Account' : 'Sign In'}
          onPress={handleSubmit}
          loading={authMutation.isPending}
        />
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1, backgroundColor: colors.background },
  container: {
    padding: spacing.lg,
    paddingTop: spacing.xl,
  },
  brand: {
    fontSize: 30,
    fontWeight: '800',
    color: colors.primary,
  },
  tagline: {
    marginTop: 6,
    marginBottom: spacing.lg,
    fontSize: 14,
    color: colors.textMuted,
  },
  toggleRow: {
    flexDirection: 'row',
    backgroundColor: colors.neutralBg,
    borderRadius: 10,
    padding: 4,
    marginBottom: spacing.md,
  },
  tab: {
    flex: 1,
    paddingVertical: 10,
    alignItems: 'center',
    borderRadius: 8,
  },
  activeTab: {
    backgroundColor: colors.surface,
  },
  tabText: {
    fontSize: 14,
    fontWeight: '600',
    color: colors.textMuted,
  },
  activeTabText: {
    color: colors.primary,
  },
  errorBanner: {
    backgroundColor: colors.dangerBg,
    borderColor: colors.danger,
    borderWidth: 1,
    borderRadius: 8,
    padding: 12,
    marginBottom: spacing.md,
  },
  errorBannerText: {
    color: colors.danger,
    fontSize: 13,
  },
  langSection: {
    marginBottom: spacing.md,
  },
  langLabel: {
    fontSize: 14,
    fontWeight: '600',
    color: colors.text,
    marginBottom: 8,
  },
  langRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  langChip: {
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 16,
    borderWidth: 1,
    borderColor: colors.border,
    backgroundColor: colors.surface,
  },
  langChipSelected: {
    borderColor: colors.primary,
    backgroundColor: '#EDF5FF',
  },
  langText: {
    fontSize: 13,
    color: colors.textMuted,
  },
  langTextSelected: {
    color: colors.primary,
    fontWeight: '700',
  },
});
