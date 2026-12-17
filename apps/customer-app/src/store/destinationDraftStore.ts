import { create } from 'zustand';
import { appConfig } from '../config/env';
import { Coordinate, Destination, LocalReferencePhoto, VerificationStatus } from '../types/api';

export interface DestinationDraft {
  editingDestinationId: string | null;
  activeDeliveryId: string | null;
  coordinate: Coordinate;
  name: string;
  address: string;
  landmarkNotes: string;
  buildingId: string | null;
  buildingName: string;
  tower: string;
  floor: string;
  flatNumber: string;
  hasMultipleGates: boolean;
  preferredEntranceId: string | null;
  selectedEntranceName: string | null;
  preferredHandoverPointId: string | null;
  selectedHandoverName: string | null;
  selectedHandoverVerificationStatus: VerificationStatus | null;
  selectedHandoverRecommendationNote: string | null;
  stagedPhoto: LocalReferencePhoto | null;
}

interface DestinationDraftState extends DestinationDraft {
  patchDraft: (partial: Partial<DestinationDraft>) => void;
  loadFromDestination: (dest: Destination) => void;
  resetDraft: () => void;
}

const initialDraft = (): DestinationDraft => ({
  editingDestinationId: null,
  activeDeliveryId: null,
  coordinate: { ...appConfig.defaultCoordinate },
  name: '',
  address: '',
  landmarkNotes: '',
  buildingId: null,
  buildingName: '',
  tower: '',
  floor: '',
  flatNumber: '',
  hasMultipleGates: false,
  preferredEntranceId: null,
  selectedEntranceName: null,
  preferredHandoverPointId: null,
  selectedHandoverName: null,
  selectedHandoverVerificationStatus: null,
  selectedHandoverRecommendationNote: null,
  stagedPhoto: null,
});

export const useDestinationDraftStore = create<DestinationDraftState>((set) => ({
  ...initialDraft(),

  patchDraft: (partial) => set((state) => ({ ...state, ...partial })),

  loadFromDestination: (dest: Destination) =>
    set({
      editingDestinationId: dest.id,
      activeDeliveryId: null,
      coordinate: { ...dest.coordinate },
      name: dest.name,
      address: dest.address,
      landmarkNotes: dest.landmarkNotes ?? '',
      buildingId: dest.buildingId ?? null,
      buildingName: dest.buildingName ?? '',
      tower: dest.tower ?? '',
      floor: dest.floor ?? '',
      flatNumber: dest.flatNumber ?? '',
      hasMultipleGates: Boolean(dest.preferredEntranceId),
      preferredEntranceId: dest.preferredEntranceId ?? null,
      selectedEntranceName: null,
      preferredHandoverPointId: dest.preferredHandoverPointId ?? null,
      selectedHandoverName: null,
      selectedHandoverVerificationStatus: null,
      selectedHandoverRecommendationNote: null,
      stagedPhoto: null,
    }),

  resetDraft: () => set(initialDraft()),
}));
