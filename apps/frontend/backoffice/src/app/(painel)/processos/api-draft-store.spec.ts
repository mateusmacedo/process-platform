import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import {
  type ApiDraftStore,
  createApiDraftStore,
  type DraftConflict,
} from './api-draft-store';

const WORKSPACE_ID = 'w-1';

const FIRST = JSON.stringify({ version: 2, marca: 'primeiro' });
const SECOND = JSON.stringify({ version: 2, marca: 'segundo' });
const MINE = JSON.stringify({ version: 2, marca: 'minha edição' });

async function opened() {
  const api = fakeProcessApi([
    { name: 'Compras', document: JSON.parse(FIRST) },
  ]);
  const draft = await api.readDraft({
    workspaceId: WORKSPACE_ID,
    processId: 'p-1',
  });
  if (!draft.ok) {
    throw new Error('Rascunho esperado.');
  }
  const onConflict = vi.fn<(conflict: DraftConflict | null) => void>();
  const onSaved = vi.fn();
  const store: ApiDraftStore = createApiDraftStore({
    api,
    workspaceId: WORKSPACE_ID,
    processId: 'p-1',
    draft: draft.value,
    onConflict,
    onSaved,
  });
  return { api, store, onConflict, onSaved };
}

describe('createApiDraftStore', () => {
  it('abre com o texto do rascunho lido e a revisão dele', async () => {
    const { store } = await opened();

    expect(JSON.parse(store.load() ?? '')).toEqual(JSON.parse(FIRST));
    expect(store.revisionId()).toBe('r-1');
    expect(store.isSaved(store.load() ?? '')).toBe(true);
    expect(store.isSaved(MINE)).toBe(false);
  });

  it('grava na revisão lida, passa para a revisão nova e avisa a gravação', async () => {
    const { api, store, onSaved } = await opened();

    await store.save(MINE);

    expect(store.revisionId()).toBe('r-2');
    expect(store.isSaved(MINE)).toBe(true);
    expect(api.draftOf('p-1')?.document).toEqual(JSON.parse(MINE));
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('rejeita com a mensagem do serviço quando a gravação falha', async () => {
    const { api, store } = await opened();
    api.failNext(
      'saveDraft',
      failed({
        kind: 'server',
        status: 502,
        problem: { type: 'process_unavailable', title: 'x', status: 502 },
      }),
    );

    await expect(store.save(MINE)).rejects.toThrow(
      'O serviço de processos não respondeu a tempo',
    );
    expect(store.revisionId()).toBe('r-1');
  });

  it('rejeita um texto que não é um documento, sem chamar o serviço', async () => {
    const { api, store } = await opened();

    await expect(store.save('texto solto')).rejects.toThrow(
      'O rascunho não pôde ser lido para gravar.',
    );
    expect(api.calls).toEqual(['readDraft:p-1']);
  });

  it('espera a escolha quando o rascunho mudou em outro lugar, e manter grava por cima', async () => {
    const { api, store, onConflict, onSaved } = await opened();
    api.writeElsewhere('p-1', JSON.parse(SECOND));

    let finished = false;
    const saving = store.save(MINE).then(() => {
      finished = true;
    });
    await vi.waitFor(() => expect(onConflict).toHaveBeenCalledTimes(1));

    expect(onConflict).toHaveBeenLastCalledWith({
      message: 'Este processo mudou em outro lugar depois que você o abriu.',
    });
    expect(finished).toBe(false);
    expect(await store.keepMine()).toBe(true);
    await saving;

    expect(finished).toBe(true);
    expect(onConflict).toHaveBeenLastCalledWith(null);
    expect(api.draftOf('p-1')?.document).toEqual(JSON.parse(MINE));
    expect(store.revisionId()).toBe('r-3');
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('descartar rejeita a gravação que esperava e tira o aviso do conflito', async () => {
    const { api, store, onConflict } = await opened();
    api.writeElsewhere('p-1', JSON.parse(SECOND));
    const saving = store.save(MINE);
    const rejected = expect(saving).rejects.toThrow(
      'O rascunho foi descartado ao recarregar o processo.',
    );
    await vi.waitFor(() => expect(onConflict).toHaveBeenCalledTimes(1));

    store.discard();

    await rejected;
    expect(onConflict).toHaveBeenLastCalledWith(null);
    expect(api.draftOf('p-1')?.document).toEqual(JSON.parse(SECOND));
  });

  it('manter continua oferecendo a escolha quando a gravação por cima não chega ao serviço', async () => {
    const { api, store, onConflict } = await opened();
    api.writeElsewhere('p-1', JSON.parse(SECOND));
    void store.save(MINE).catch(() => undefined);
    await vi.waitFor(() => expect(onConflict).toHaveBeenCalledTimes(1));
    api.failNext('saveDraft', failed({ kind: 'network' }));

    expect(await store.keepMine()).toBe(false);

    expect(onConflict).not.toHaveBeenCalledWith(null);
    expect(await store.keepMine()).toBe(true);
  });

  it('manter volta a esperar quando o rascunho mudou de novo no meio da escolha', async () => {
    const { api, store, onConflict } = await opened();
    api.writeElsewhere('p-1', JSON.parse(SECOND));
    void store.save(MINE).catch(() => undefined);
    await vi.waitFor(() => expect(onConflict).toHaveBeenCalledTimes(1));
    api.writeElsewhere('p-1', JSON.parse(FIRST));

    expect(await store.keepMine()).toBe(false);
    expect(await store.keepMine()).toBe(true);
    expect(api.draftOf('p-1')?.document).toEqual(JSON.parse(MINE));
  });

  it('manter e descartar sem gravação à espera não fazem nada', async () => {
    const { store, onConflict } = await opened();

    expect(await store.keepMine()).toBe(true);
    expect(() => store.discard()).not.toThrow();
    expect(onConflict).toHaveBeenLastCalledWith(null);
  });
});
