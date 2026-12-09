import type { DraftStore } from './use-draft';

export interface MemoryDraftStore extends DraftStore {
  saved: string | null;
  failNext: boolean;
}

/** O rascunho guardado em memória; `failNext` faz a próxima gravação falhar. */
export function memoryDraftStore(
  saved: string | null = null,
): MemoryDraftStore {
  const store: MemoryDraftStore = {
    saved,
    failNext: false,
    load: () => store.saved,
    async save(text) {
      if (store.failNext) {
        store.failNext = false;
        throw new Error('cota cheia');
      }
      store.saved = text;
    },
  };
  return store;
}
