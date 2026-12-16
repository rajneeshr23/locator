import React, { useEffect } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { colors } from '../components/theme';
import { AuthScreen } from '../features/authentication/AuthScreen';
import { AddressDetailsScreen } from '../features/destinations/AddressDetailsScreen';
import { BuildingTowerScreen } from '../features/destinations/BuildingTowerScreen';
import { CustomerHomeScreen } from '../features/destinations/CustomerHomeScreen';
import { DestinationSearchScreen } from '../features/destinations/DestinationSearchScreen';
import { DestinationSummaryScreen } from '../features/destinations/DestinationSummaryScreen';
import { EntranceSelectionScreen } from '../features/destinations/EntranceSelectionScreen';
import { MapPinSelectionScreen } from '../features/destinations/MapPinSelectionScreen';
import { HandoverPointSelectionScreen } from '../features/handover-points/HandoverPointSelectionScreen';
import { PhotoUploadScreen } from '../features/photo-upload/PhotoUploadScreen';
import { DeliveryChatScreen } from '../features/communication/DeliveryChatScreen';
import { useAuthStore } from '../store/authStore';
import { RootStackParamList } from './navigationTypes';

const Stack = createNativeStackNavigator<RootStackParamList>();

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 30_000,
    },
  },
});

function RootNavigator() {
  const { accessToken, hydrated, hydrate } = useAuthStore();

  useEffect(() => {
    hydrate();
  }, [hydrate]);

  if (!hydrated) {
    return (
      <View style={styles.splash}>
        <ActivityIndicator size="large" color={colors.primary} />
      </View>
    );
  }

  return (
    <NavigationContainer>
      <Stack.Navigator
        screenOptions={{
          headerStyle: { backgroundColor: colors.surface },
          headerTintColor: colors.text,
          headerTitleStyle: { fontWeight: '700' },
        }}
      >
        {!accessToken ? (
          <Stack.Screen
            name="Auth"
            component={AuthScreen}
            options={{ headerShown: false }}
          />
        ) : (
          <>
            <Stack.Screen
              name="CustomerHome"
              component={CustomerHomeScreen}
              options={{ title: 'Locator' }}
            />
            <Stack.Screen
              name="DestinationSearch"
              component={DestinationSearchScreen}
              options={{ title: 'Search Location' }}
            />
            <Stack.Screen
              name="MapPinSelection"
              component={MapPinSelectionScreen}
              options={{ title: 'Map Pin' }}
            />
            <Stack.Screen
              name="AddressDetails"
              component={AddressDetailsScreen}
              options={{ title: 'Address Details' }}
            />
            <Stack.Screen
              name="BuildingTower"
              component={BuildingTowerScreen}
              options={{ title: 'Building & Tower' }}
            />
            <Stack.Screen
              name="EntranceSelection"
              component={EntranceSelectionScreen}
              options={{ title: 'Entrance Selection' }}
            />
            <Stack.Screen
              name="HandoverPointSelection"
              component={HandoverPointSelectionScreen}
              options={{ title: 'Handover Point' }}
            />
            <Stack.Screen
              name="PhotoUpload"
              component={PhotoUploadScreen}
              options={{ title: 'Reference Photo' }}
            />
            <Stack.Screen
              name="DestinationSummary"
              component={DestinationSummaryScreen}
              options={{ title: 'Destination Summary' }}
            />
            <Stack.Screen
              name="DeliveryChat"
              component={DeliveryChatScreen}
              options={{ title: 'Delivery Chat' }}
            />
          </>
        )}
      </Stack.Navigator>
    </NavigationContainer>
  );
}

export default function App() {
  return (
    <SafeAreaProvider>
      <QueryClientProvider client={queryClient}>
        <RootNavigator />
      </QueryClientProvider>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  splash: {
    flex: 1,
    justifyContent: 'center',
    alignItems: 'center',
    backgroundColor: colors.background,
  },
});
