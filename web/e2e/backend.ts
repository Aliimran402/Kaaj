import path from 'node:path';

// Where the end-to-end backend runs and writes, shared by the global setup and the tests.

export const E2E_PORT = Number(process.env.KAAJ_E2E_PORT || 8092);

/** Its own database in the Docker Postgres, made fresh on every run. Only names starting with kaaj_e2e are allowed. */
export const E2E_DATABASE = process.env.KAAJ_E2E_DATABASE || 'kaaj_e2e';

/** The admin the backend creates in the empty database (AdminBootstrap). */
export const E2E_ADMIN = { email: 'admin@e2e.kaaj.test', password: 'e2e-admin-password' };

export const REPO = path.resolve(import.meta.dirname, '..', '..');

/** target/ is git-ignored: the backend's log (sign-up codes are read from it) and its uploads. */
export const OUTPUT = path.join(REPO, 'target', 'e2e');
export const BACKEND_LOG = path.join(OUTPUT, 'backend.log');
