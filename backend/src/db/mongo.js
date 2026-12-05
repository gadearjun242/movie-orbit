import mongoose from 'mongoose';
import { logError, logInfo } from '../middleware/requestLogger.js';

let isConnected = false;

export async function connectMongo(env) {
  if (!env.mongoUri) {
    logInfo('mongo_not_configured', {
      message: 'MONGODB_URI is empty; running in unconfigured readiness mode.'
    });
    return false;
  }

  if (mongoose.connection.readyState === 1) {
    isConnected = true;
    return true;
  }

  try {
    await mongoose.connect(env.mongoUri, {
      dbName: env.mongoDbName,
      maxPoolSize: 10,
      serverSelectionTimeoutMS: 5000
    });
    isConnected = true;
    logInfo('mongo_connected', { dbName: env.mongoDbName });
    return true;
  } catch (err) {
    isConnected = false;
    logError('mongo_connection_failed', { errorMessage: err.message });
    throw err;
  }
}

export function getMongoStatus() {
  const readyState = mongoose.connection.readyState;
  return {
    connected: readyState === 1 || isConnected,
    readyState
  };
}

export async function disconnectMongo() {
  if (mongoose.connection.readyState !== 0) {
    await mongoose.disconnect();
    isConnected = false;
  }
}
