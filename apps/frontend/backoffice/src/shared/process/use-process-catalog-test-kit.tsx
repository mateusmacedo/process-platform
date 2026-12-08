import {
  type RenderHookResult,
  renderHook,
  waitFor,
} from '@testing-library/react';
import type { MockInstance } from 'vitest';

import type { CreationResult, ProcessCatalog } from './catalog';
import { createDefinition } from './catalog-changes';
import { parseCatalog, serializeCatalog } from './catalog-format';
import { CATALOG_STORAGE_KEY, type CatalogStore } from './catalog-store';
import { testDefinition } from './catalog-test-data';
import {
  type ProcessCatalogAccess,
  useProcessCatalog,
} from './use-process-catalog';

export const AT = '2026-11-26T15:00:00.000Z';

export const stored: ProcessCatalog = { definitions: [testDefinition()] };

export const fromOtherTab: ProcessCatalog = {
  definitions: [testDefinition({ id: 'process-2', name: 'Cobrança' })],
};

export function storeCatalog(catalog: ProcessCatalog): void {
  localStorage.setItem(CATALOG_STORAGE_KEY, serializeCatalog(catalog));
}

export function storedNames(): string[] {
  const catalog = parseCatalog(localStorage.getItem(CATALOG_STORAGE_KEY));
  return catalog?.definitions.map((definition) => definition.name) ?? [];
}

export function names(access: ProcessCatalogAccess): string[] {
  return access.catalog.definitions.map((definition) => definition.name);
}

/** Mudança que cria o processo de nome `name`. */
export function creating(
  name: string,
): (catalog: ProcessCatalog) => CreationResult {
  return (catalog: ProcessCatalog) =>
    createDefinition({ catalog, name, at: AT });
}

/** O armazenamento do navegador cheio: toda gravação falha. */
export function refuseWrites(): MockInstance<Storage['setItem']> {
  return vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
    throw new DOMException('cheio', 'QuotaExceededError');
  });
}

/** O hook com a primeira leitura do catálogo já feita. */
export async function renderLoaded(
  store?: CatalogStore,
): Promise<RenderHookResult<ProcessCatalogAccess, unknown>> {
  const view = renderHook(() => useProcessCatalog(store));
  await waitFor(() => expect(view.result.current.loaded).toBe(true));
  return view;
}
