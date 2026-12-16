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
};

export type AppScreenProps<T extends keyof RootStackParamList> = NativeStackScreenProps<
  RootStackParamList,
  T
>;
