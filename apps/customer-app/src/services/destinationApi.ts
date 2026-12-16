import { apiRequest } from './apiClient';
import {
  Destination,
  DestinationUpsertInput,
  PageResponse,
} from '../types/api';

export const destinationApi = {
  list(page = 0, size = 20): Promise<PageResponse<Destination>> {
    return apiRequest<PageResponse<Destination>>(
      `/destinations?page=${page}&size=${size}`,
      { method: 'GET' }
    );
  },

  getById(id: string): Promise<Destination> {
    return apiRequest<Destination>(`/destinations/${id}`, { method: 'GET' });
  },

  create(input: DestinationUpsertInput): Promise<Destination> {
    return apiRequest<Destination>('/destinations', {
      method: 'POST',
      body: input,
    });
  },

  update(id: string, input: DestinationUpsertInput): Promise<Destination> {
    return apiRequest<Destination>(`/destinations/${id}`, {
      method: 'PUT',
      body: input,
    });
  },

  selectEntrance(id: string, entranceId: string, instructions?: string): Promise<Destination> {
    return apiRequest<Destination>(`/destinations/${id}/entrances`, {
      method: 'POST',
      body: { entranceId, instructions: instructions ?? null },
    });
  },
};
