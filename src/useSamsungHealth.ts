import { useEffect, useState } from 'react';
import { Platform } from 'react-native';
import NativeSamsungHealth from './NativeSamsungHealth';

export const isSamsungHealthNotInstalledError = (error: unknown): boolean => {
  const code = (error as any)?.code;
  const message = String((error as any)?.message || error || '').toLowerCase();

  return (
    code === 3000 ||
    code === '3000' ||
    message.includes('3000') ||
    message.includes('not installed')
  );
};

export const isSamsungHealthInstalled = async (): Promise<boolean> => {
  if (Platform.OS !== 'android') return false;

  try {
    const installed = await NativeSamsungHealth.isSamsungHealthInstalled();
    return !!installed;
  } catch {
    // fallback: try initializing
  }

  try {
    await NativeSamsungHealth.initialize();
    return true;
  } catch (error) {
    if (isSamsungHealthNotInstalledError(error)) return false;
  }

  try {
    const result = await NativeSamsungHealth.checkConnection();
    return !!result?.connected;
  } catch (error) {
    if (isSamsungHealthNotInstalledError(error)) return false;
  }

  return false;
};

export const useSamsungHealth = () => {
  const [isConnected, setIsConnected] = useState(false);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    checkConnection();
  }, []);

  const checkConnection = async () => {
    if (Platform.OS !== 'android') {
      setIsConnected(false);
      setIsLoading(false);
      return false;
    }

    const installed = await isSamsungHealthInstalled();
    if (!installed) {
      setIsConnected(false);
      setIsLoading(false);
      return false;
    }

    setIsLoading(true);
    try {
      const result = await NativeSamsungHealth.checkConnection();
      const connected = !!result.connected;
      setIsConnected(connected);
      return connected;
    } catch (error) {
      console.error('Error checking connection:', error);
      setIsConnected(false);
      return false;
    } finally {
      setIsLoading(false);
    }
  };

  const login = async () => {
    setIsLoading(true);
    try {
      const installed = await isSamsungHealthInstalled();
      if (!installed) {
        setIsConnected(false);
        return false;
      }

      await NativeSamsungHealth.initialize();
      await NativeSamsungHealth.requestPermissions();
      const result = await NativeSamsungHealth.checkConnection();

      const connected = !!result.connected;
      setIsConnected(connected);
      return connected;
    } catch (error) {
      if (!isSamsungHealthNotInstalledError(error)) {
        console.error('Error logging in:', error);
      }
      setIsConnected(false);
      return false;
    } finally {
      setIsLoading(false);
    }
  };

  const logout = async () => {
    setIsConnected(false);
  };

  const getSteps = async () => {
    if (!isConnected) return [];
    try {
      return await NativeSamsungHealth.readStepHistory();
    } catch (error) {
      console.error('Error getting steps:', error);
      return [];
    }
  };

  const getActivities = async () => {
    if (!isConnected) return [];
    try {
      return await NativeSamsungHealth.readExercises();
    } catch (error) {
      console.error('Error getting activities:', error);
      return [];
    }
  };

  return {
    isConnected,
    isLoading,
    login,
    logout,
    getSteps,
    getActivities,
    checkConnection,
  };
};
