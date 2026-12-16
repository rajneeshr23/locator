module.exports = {
  preset: 'react-native',
  testTimeout: 15000,
  setupFilesAfterEnv: ['<rootDir>/jest.setup.js'],
  transformIgnorePatterns: [
    'node_modules[/\\\\](?!(\\.pnpm[/\\\\])?((jest-)?react-native|@react-native|@react-navigation|@rnmapbox|@tanstack))',
  ],
  moduleNameMapper: {
    '^@/(.*)$': '<rootDir>/src/$1',
  },
};
