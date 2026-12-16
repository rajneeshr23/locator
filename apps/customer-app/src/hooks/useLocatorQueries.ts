import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { authApi } from '../services/authApi';
import { destinationApi } from '../services/destinationApi';
import { geospatialApi } from '../services/geospatialApi';
import { handoverApi, SelectHandoverInput } from '../services/handoverApi';
import {
  Coordinate,
  CreateBuildingInput,
  CreateEntranceInput,
  CreateHandoverPointInput,
  DestinationUpsertInput,
} from '../types/api';

export const queryKeys = {
  me: ['auth', 'me'] as const,
  destinations: ['destinations'] as const,
  buildings: (query: string) => ['geospatial', 'buildings', query] as const,
  buildingEntrances: (buildingId: string) => ['geospatial', 'building-entrances', buildingId] as const,
  nearbyEntrances: (lat: number, lon: number) => ['geospatial', 'nearby-entrances', lat, lon] as const,
  buildingHandovers: (buildingId: string) => ['geospatial', 'building-handovers', buildingId] as const,
  nearbyHandovers: (lat: number, lon: number) => ['geospatial', 'nearby-handovers', lat, lon] as const,
  handoverRecommendations: (
    buildingId: string | null,
    destinationId: string | null,
    preferredPointId: string | null,
    lat: number,
    lon: number
  ) => ['handover', 'recommendations', buildingId, destinationId, preferredPointId, lat, lon] as const,
};

export function useMeQuery(enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.me,
    queryFn: () => authApi.getMe(),
    enabled,
  });
}

export function useDestinationsQuery(enabled: boolean) {
  return useQuery({
    queryKey: queryKeys.destinations,
    queryFn: () => destinationApi.list(0, 20),
    enabled,
  });
}

export function useSearchBuildingsQuery(query: string, enabled = true) {
  return useQuery({
    queryKey: queryKeys.buildings(query),
    queryFn: () => geospatialApi.searchBuildings(query, 0, 20),
    enabled,
  });
}

export function useEntrancesForLocationQuery(
  buildingId: string | null,
  coordinate: Coordinate
) {
  return useQuery({
    queryKey: buildingId
      ? queryKeys.buildingEntrances(buildingId)
      : queryKeys.nearbyEntrances(coordinate.latitude, coordinate.longitude),
    queryFn: async () => {
      if (buildingId) {
        return geospatialApi.getBuildingEntrances(buildingId);
      }
      return geospatialApi.findNearbyEntrances(coordinate.latitude, coordinate.longitude, 500);
    },
  });
}

export function useHandoverPointsForLocationQuery(
  buildingId: string | null,
  coordinate: Coordinate
) {
  return useQuery({
    queryKey: buildingId
      ? queryKeys.buildingHandovers(buildingId)
      : queryKeys.nearbyHandovers(coordinate.latitude, coordinate.longitude),
    queryFn: async () => {
      if (buildingId) {
        return geospatialApi.getBuildingHandoverPoints(buildingId);
      }
      return geospatialApi.findNearbyHandoverPoints(coordinate.latitude, coordinate.longitude, 500);
    },
  });
}

export function useSaveDestinationMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (params: { id?: string | null; payload: DestinationUpsertInput }) => {
      if (params.id) {
        return destinationApi.update(params.id, params.payload);
      }
      return destinationApi.create(params.payload);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.destinations });
    },
  });
}

export function useCreateBuildingMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateBuildingInput) => geospatialApi.createBuilding(input),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['geospatial', 'buildings'] });
    },
  });
}

export function useCreateEntranceMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateEntranceInput) => geospatialApi.createEntrance(input),
    onSuccess: (_, vars) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.buildingEntrances(vars.buildingId) });
    },
  });
}

export function useCreateHandoverPointMutation() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateHandoverPointInput) => geospatialApi.createHandoverPoint(input),
    onSuccess: (_, vars) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.buildingHandovers(vars.buildingId) });
      queryClient.invalidateQueries({ queryKey: ['handover', 'recommendations'] });
    },
  });
}

export function useHandoverRecommendationsQuery(params: {
  buildingId: string | null;
  destinationId: string | null;
  coordinate: Coordinate;
  customerPreferredPointId: string | null;
  enabled?: boolean;
}) {
  return useQuery({
    queryKey: queryKeys.handoverRecommendations(
      params.buildingId,
      params.destinationId,
      params.customerPreferredPointId,
      params.coordinate.latitude,
      params.coordinate.longitude
    ),
    queryFn: () =>
      handoverApi.getRecommendations({
        buildingId: params.buildingId,
        destinationId: params.destinationId,
        destinationCoordinate: params.coordinate,
        customerPreferredPointId: params.customerPreferredPointId,
      }),
    enabled: params.enabled ?? Boolean(params.buildingId || params.destinationId),
  });
}

export function useSelectHandoverMutation() {
  return useMutation({
    mutationFn: (input: SelectHandoverInput) => handoverApi.selectHandoverPoint(input),
  });
}
