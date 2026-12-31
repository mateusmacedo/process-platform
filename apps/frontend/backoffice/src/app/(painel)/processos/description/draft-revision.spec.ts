import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { createApiDraftStore } from '../api-draft-store';

const FIRST = JSON.stringify({ version: 2, marca: 'primeiro' });
const SECOND = JSON.stringify({ version: 2, marca: 'segundo' });

async function opened() {
  const api = fakeProcessApi([
    { name: 'Compras', document: JSON.parse(FIRST) },
  ]);
  const draft = await api.readDraft({ workspaceId: 'w-1', processId: 'p-1' });
  if (!draft.ok) {
    throw new Error('rascunho ausente no falso');
  }
  const store = createApiDraftStore({
    api,
    workspaceId: 'w-1',
    processId: 'p-1',
    draft: draft.value,
    onConflict: vi.fn(),
    onSaved: vi.fn(),
  });
  return { store, number: draft.value.revision.number };
}

describe('createApiDraftStore: número da revisão', () => {
  it('começa na revisão lida', async () => {
    const { store, number } = await opened();

    expect(store.revisionNumber()).toBe(number);
  });

  it('passa para a revisão que gravou', async () => {
    const { store, number } = await opened();

    await store.save(SECOND);

    expect(store.revisionNumber()).toBe(number + 1);
  });
});
