import { apiRequest } from './apiClient';
import {
  Coordinate,
  HandoverRecommendationResponse,
  SelectHandoverPointResponse,
} from '../types/api';

export interface HandoverRecommendationInput {
  deliveryId?: string | null;
  destinationId?: string | null;
  buildingId?: string | null;
  destinationCoordinate?: Coordinate | null;
  customerPreferredPointId?: string | null;
}

export interface SelectHandoverInput {
  deliveryId: string;
  destinationId?: string | null;
  handoverPointId: string;
  overrideCustomerPreference?: boolean;
  reason?: string | null;
}

export const handoverApi = {
  getRecommendations(input: HandoverRecommendationInput): Promise<HandoverRecommendationResponse> {
    return apiRequest<HandoverRecommendationResponse>('/handover/recommendations', {
      method: 'POST',
      body: input,
    });
  },

  selectHandoverPoint(input: SelectHandoverInput): Promise<SelectHandoverPointResponse> {
    return apiRequest<SelectHandoverPointResponse>('/handover/select', {
      method: 'POST',
      body: input,
    });
  },
};
