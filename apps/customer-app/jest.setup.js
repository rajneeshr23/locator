jest.mock('@react-native-async-storage/async-storage', () =>
  require('@react-native-async-storage/async-storage/jest/async-storage-mock')
);

jest.mock('@rnmapbox/maps', () => {
  const React = require('react');
  const { View } = require('react-native');
  return {
    __esModule: true,
    default: {
      setAccessToken: jest.fn(),
    },
    MapView: (props) => React.createElement(View, { testID: 'mapbox-map-view', ...props }, props.children),
    Camera: (props) => React.createElement(View, { testID: 'mapbox-camera', ...props }),
    PointAnnotation: (props) =>
      React.createElement(View, { testID: 'mapbox-point-annotation', ...props }, props.children),
  };
});

jest.mock('react-native-image-picker', () => ({
  launchCamera: jest.fn(),
  launchImageLibrary: jest.fn(),
}));
