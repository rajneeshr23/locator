import { NativeStackScreenProps } from '@react-navigation/native-stack';

export type RootStackParamList = {
  Auth: undefined;
  CustomerHome: undefined;
  DestinationSearch: undefined;
  MapPinSelection: undefined;
  AddressDetails: undefined;
  BuildingTower: undefined;
  EntranceSelection: undefined;
  HandoverPointSelection: undefined;
  PhotoUpload: undefined;
  DestinationSummary: undefined;
  DeliveryChat:
    | {
        deliveryId?: string;
        deliveryPartnerId?: string;
        landmark?: string;
        entranceName?: string;
        gateNumber?: string;
        flatNumber?: string;
      }
    | undefined;
};

export type AppScreenProps<T extends keyof RootStackParamList> = NativeStackScreenProps<
  RootStackParamList,
  T
>;
