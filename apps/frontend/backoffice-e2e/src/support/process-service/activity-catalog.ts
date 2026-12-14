import { readdirSync, readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';

import type { JsonObject } from './records';

const CATALOG_ROOT = join(workspaceRoot, 'packages', 'contracts', 'activities');
/** As entradas são `<nome>.v<versão>.json`; o meta-esquema da pasta não é entrada. */
const ENTRY_FILE = /\.v\d+\.json$/;

let sharedCatalog: readonly JsonObject[] | null = null;

function readCatalog(): readonly JsonObject[] {
  const files = readdirSync(CATALOG_ROOT)
    .filter((file) => ENTRY_FILE.test(file))
    .sort();
  const entries: JsonObject[] = [];
  for (const file of files) {
    const text = readFileSync(join(CATALOG_ROOT, file), 'utf8');
    entries.push(JSON.parse(text) as JsonObject);
  }
  return entries;
}

/**
 * WHY: o catálogo de atividades tem uma fonte só, `packages/contracts/activities`, que o `process` copia no build e
 * serve como está; o falso lê os mesmos arquivos, em vez de uma cópia que divergiria.
 */
export function activityCatalog(): readonly JsonObject[] {
  if (sharedCatalog === null) {
    sharedCatalog = readCatalog();
  }
  return sharedCatalog;
}
