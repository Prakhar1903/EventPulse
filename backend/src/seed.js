import { CURATED_EVENTS } from './routes/discover.js';

console.log('--- EventPulse Seeder ---');
console.log(`Loaded ${CURATED_EVENTS.length} curated student events:`);
CURATED_EVENTS.forEach((e, idx) => {
  console.log(`${idx + 1}. [${e.category.toUpperCase()}] ${e.title} - Deadline: ${e.registrationDeadlineIso}`);
});
console.log('\nSeed script executed successfully.');
