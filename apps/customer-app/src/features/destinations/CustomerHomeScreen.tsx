import React from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { AppScreenProps } from '../../app/navigationTypes';
import { LoadingErrorView } from '../../components/LoadingErrorView';
import { PrimaryButton } from '../../components/PrimaryButton';
import { StatusBadge } from '../../components/StatusBadge';
import { colors, spacing } from '../../components/theme';
import { useDestinationsQuery, useMeQuery } from '../../hooks/useLocatorQueries';
import { authApi } from '../../services/authApi';
import { useAuthStore } from '../../store/authStore';
import { useDestinationDraftStore } from '../../store/destinationDraftStore';
import { Destination } from '../../types/api';

export function CustomerHomeScreen({ navigation }: AppScreenProps<'CustomerHome'>) {
  const { user, refreshToken, clearSession } = useAuthStore();
  const { resetDraft, loadFromDestination } = useDestinationDraftStore();

  const meQuery = useMeQuery(Boolean(user));
  const destinationsQuery = useDestinationsQuery(Boolean(user));

  const profile = meQuery.data ?? user;

  const handleAddDestination = () => {
    resetDraft();
    navigation.navigate('DestinationSearch');
  };

  const handleOpenDestination = (dest: Destination) => {
    loadFromDestination(dest);
    navigation.navigate('DestinationSummary');
  };

  const handleLogout = async () => {
    try {
      if (refreshToken) {
        await authApi.logout(refreshToken);
      }
    } catch {
      // Clear local session even if token already expired
    } finally {
      await clearSession();
    }
  };

  const renderItem = ({ item }: { item: Destination }) => (
    <Pressable style={styles.card} onPress={() => handleOpenDestination(item)}>
      <View style={styles.cardHeader}>
        <Text style={styles.cardTitle}>{item.name}</Text>
        <StatusBadge status={item.verificationStatus} />
      </View>
      <Text style={styles.cardAddress}>{item.address}</Text>
      {item.buildingName ? (
        <Text style={styles.cardMeta}>
          {item.buildingName}
          {item.tower ? ` • Tower ${item.tower}` : ''}
          {item.flatNumber ? ` • Flat ${item.flatNumber}` : ''}
        </Text>
      ) : null}
      <Text style={styles.coords}>
        {item.coordinate.latitude.toFixed(5)}, {item.coordinate.longitude.toFixed(5)}
      </Text>
    </Pressable>
  );

  return (
    <View style={styles.container}>
      <View style={styles.headerCard}>
        <View style={styles.headerText}>
          <Text style={styles.greeting}>Hello, {profile?.name ?? 'Customer'}</Text>
          <Text style={styles.subtext}>
            {profile?.email} • Language: {(profile?.preferredLanguage ?? 'en').toUpperCase()}
          </Text>
        </View>
        <Pressable onPress={handleLogout} testID="btn-logout">
          <Text style={styles.logout}>Sign out</Text>
        </Pressable>
      </View>

      <View style={styles.actions}>
        <PrimaryButton
          testID="btn-add-destination"
          title="Add New Delivery Destination"
          onPress={handleAddDestination}
        />
        <View style={{ height: spacing.xs }} />
        <PrimaryButton
          testID="btn-open-delivery-chat"
          title="Delivery Chat & Quick Templates"
          onPress={() => navigation.navigate('DeliveryChat')}
        />
      </View>

      <Text style={styles.sectionTitle}>Saved Destinations</Text>

      <LoadingErrorView
        loading={destinationsQuery.isLoading}
        error={destinationsQuery.error ? (destinationsQuery.error as Error).message : null}
        loadingLabel="Loading your destinations..."
        onRetry={() => destinationsQuery.refetch()}
      />

      {!destinationsQuery.isLoading && !destinationsQuery.error ? (
        <FlatList
          data={destinationsQuery.data?.items ?? []}
          keyExtractor={(item) => item.id}
          renderItem={renderItem}
          refreshing={destinationsQuery.isRefetching}
          onRefresh={() => destinationsQuery.refetch()}
          ListEmptyComponent={
            <View style={styles.emptyCard}>
              <Text style={styles.emptyTitle}>No saved destinations yet</Text>
              <Text style={styles.emptyText}>
                Add your building, exact entrance gate, and preferred handover point so delivery partners arrive without calling for directions.
              </Text>
            </View>
          }
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: colors.background,
    padding: spacing.md,
  },
  headerCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: spacing.md,
  },
  headerText: {
    flex: 1,
  },
  greeting: {
    fontSize: 18,
    fontWeight: '700',
    color: colors.text,
  },
  subtext: {
    marginTop: 2,
    fontSize: 13,
    color: colors.textMuted,
  },
  logout: {
    color: colors.danger,
    fontWeight: '600',
    fontSize: 13,
    marginLeft: spacing.sm,
  },
  actions: {
    marginBottom: spacing.md,
  },
  sectionTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.text,
    marginBottom: spacing.sm,
  },
  card: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.md,
    borderWidth: 1,
    borderColor: colors.border,
    marginBottom: spacing.sm,
  },
  cardHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginBottom: 4,
  },
  cardTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.text,
  },
  cardAddress: {
    fontSize: 14,
    color: colors.text,
    marginBottom: 4,
  },
  cardMeta: {
    fontSize: 13,
    color: colors.textMuted,
    marginBottom: 4,
  },
  coords: {
    fontSize: 12,
    color: colors.primary,
  },
  emptyCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: spacing.lg,
    borderWidth: 1,
    borderColor: colors.border,
    alignItems: 'center',
  },
  emptyTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.text,
    marginBottom: 6,
  },
  emptyText: {
    fontSize: 13,
    color: colors.textMuted,
    textAlign: 'center',
  },
});
