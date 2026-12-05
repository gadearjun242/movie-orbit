import mongoose from 'mongoose';
import { loadEnv } from '../config/env.js';
import { connectMongo, disconnectMongo } from './mongo.js';
import { ensureMongoIndexes } from './indexes.js';
import { logError, logInfo } from '../middleware/requestLogger.js';

async function main() {
  const env = loadEnv();
  if (!env.mongoUri) {
    throw new Error('MONGODB_URI is required to run database index migrations.');
  }
  await connectMongo(env);
  const results = await ensureMongoIndexes(mongoose.connection.db);
  logInfo('mongo_indexes_synced', { count: results.length });
  await disconnectMongo();
}

main().catch(async (err) => {
  logError('mongo_migration_failed', { errorMessage: err.message });
  await disconnectMongo();
  process.exit(1);
});
