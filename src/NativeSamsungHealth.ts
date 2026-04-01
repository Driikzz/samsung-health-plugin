import { NativeModules, Platform } from 'react-native';

const LINKING_ERROR =
  "The package 'react-native-samsung-health' doesn't seem to be linked. Make sure:\n" +
  '- You rebuilt the app after installing the package\n' +
  '- You are not using Expo Go\n';

const NativeSamsungHealth = NativeModules.SamsungHealthModule
  ? NativeModules.SamsungHealthModule
  : new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      }
    );

export default NativeSamsungHealth as {
  isSamsungHealthInstalled(): Promise<boolean>;
  initialize(): Promise<string>;
  requestPermissions(): Promise<string>;
  checkConnection(): Promise<{ steps: boolean; exercise: boolean; connected: boolean }>;
  readStepCount(): Promise<string>;
  readStepHistory(): Promise<Array<{ date: string; value: number }>>;
  readExercises(): Promise<Array<{
    startTime: string;
    endTime: string;
    type: string;
    distance: string;
    duration: string;
  }>>;
};
