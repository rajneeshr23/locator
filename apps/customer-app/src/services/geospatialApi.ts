import { apiRequest } from './apiClient';
import {
  Building,
  BuildingDetails,
  Coordinate,
  CreateBuildingInput,
  CreateEntranceInput,
  CreateHandoverPointInput,
  Entrance,
  GeofenceCheckResult,
  HandoverPoint,
  PageResponse,
} from '../types/api';

export const geospatialApi = {
  searchBuildings(query = '', page = 0, size = 20): Promise<PageResponse<Building>> {
    const q = encodeURIComponent(query.trim());
    return apiRequest<PageResponse<Building>>(
      `/geospatial/buildings?query=${q}&page=${page}&size=${size}`,
      { method: 'GET' }
    );
  },

  getBuildingDetails(buildingId: string): Promise<BuildingDetails> {
    return apiRequest<BuildingDetails>(
      `/geospatial/buildings/${buildingId}/details`,
      { method: 'GET' }
    );
  },

  createBuilding(input: CreateBuildingInput): Promise<Building> {
    return apiRequest<Building>('/geospatial/buildings', {
      method: 'POST',
      body: input,
    });
  },

  findNearbyEntrances(
    latitude: number,
    longitude: number,
    radiusMeters = 500
  ): Promise<Entrance[]> {
    return apiRequest<Entrance[]>(
      `/geospatial/entrances/nearby?latitude=${latitude}&longitude=${longitude}&radiusMeters=${radiusMeters}`,
      { method: 'GET' }
    );
  },

  getBuildingEntrances(buildingId: string): Promise<Entrance[]> {
    return apiRequest<Entrance[]>(
      `/geospatial/buildings/${buildingId}/entrances`,
      { method: 'GET' }
    );
  },

  createEntrance(input: CreateEntranceInput): Promise<Entrance> {
    return apiRequest<Entrance>('/geospatial/entrances', {
      method: 'POST',
      body: input,
    });
  },

  findNearbyHandoverPoints(
    latitude: number,
    longitude: number,
    radiusMeters = 500
  ): Promise<HandoverPoint[]> {
    return apiRequest<HandoverPoint[]>(
      `/geospatial/handover-points/nearby?latitude=${latitude}&longitude=${longitude}&radiusMeters=${radiusMeters}`,
      { method: 'GET' }
    );
  },

  getBuildingHandoverPoints(buildingId: string): Promise<HandoverPoint[]> {
    return apiRequest<HandoverPoint[]>(
      `/geospatial/buildings/${buildingId}/handover-points`,
      { method: 'GET' }
    );
  },

  createHandoverPoint(input: CreateHandoverPointInput): Promise<HandoverPoint> {
    return apiRequest<HandoverPoint>('/geospatial/handover-points', {
      method: 'POST',
      body: input,
    });
  },

  checkGeofence(
    buildingId: string,
    coordinate: Coordinate,
    radiusMeters = 50
  ): Promise<GeofenceCheckResult> {
    return apiRequest<GeofenceCheckResult>('/geospatial/geofence/check', {
      method: 'POST',
      body: { buildingId, coordinate, radiusMeters },
    });
  },
};
