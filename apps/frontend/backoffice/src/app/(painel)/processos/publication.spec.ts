import { failed, succeeded } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { type ApiDraftStore, createApiDraftStore } from './api-draft-store';
import {
  createPublishKeys,
  type PublishDraftParams,
  publishBlocker,
  publishDraft,
} from './publication';

const WORKSPACE_ID = 'w-1';

interface Opened {
  readonly api: ReturnType<typeof fakeProcessApi>;
  readonly store: ApiDraftStore;
}

async function opened(): Promise<Opened> {
  const api = fakeProcessApi([{ name: 'Compras' }]);
  const draft = await api.readDraft({
    workspaceId: WORKSPACE_ID,
    processId: 'p-1',
  });
  if (!draft.ok) {
    throw new Error('Rascunho esperado.');
  }
  const store = createApiDraftStore({
    api,
    workspaceId: WORKSPACE_ID,
    processId: 'p-1',
    draft: draft.value,
    onConflict: vi.fn(),
  });
  return { api, store };
}

function publication(
  api: ProcessApi,
  store: ApiDraftStore,
  documentText: string,
): PublishDraftParams {
  return {
    api,
    workspaceId: WORKSPACE_ID,
    processId: 'p-1',
    store,
    documentText,
    keys: createPublishKeys(),
  };
}

const NEW_DRAWING = JSON.stringify({ version: 2, marca: 'novo desenho' });

describe('publishDraft', () => {
  it('grava o rascunho e pede a versão da revisão gravada', async () => {
    const { api, store } = await opened();

    const outcome = await publishDraft(publication(api, store, NEW_DRAWING));

    expect(outcome).toEqual({ kind: 'published', version: 1 });
    expect(api.draftOf('p-1')?.document).toEqual({
      version: 2,
      marca: 'novo desenho',
    });
    expect(api.versionsOf('p-1')[0]?.sourceRevision).toBe('r-2');
  });

  it('não grava de novo o rascunho que a tela já tem gravado', async () => {
    const { api, store } = await opened();

    const outcome = await publishDraft(
      publication(api, store, store.load() ?? ''),
    );

    expect(outcome).toEqual({ kind: 'published', version: 1 });
    expect(api.calls).not.toContain('saveDraft:p-1');
  });

  it('recusa a revisão que já virou versão, com a mensagem do code', async () => {
    const { api, store } = await opened();
    await publishDraft(publication(api, store, NEW_DRAWING));

    const outcome = await publishDraft(publication(api, store, NEW_DRAWING));

    expect(outcome).toEqual({
      kind: 'refused',
      message: 'Esta revisão do rascunho já foi publicada como uma versão.',
    });
  });

  it('recusa o grafo inválido sem criar versão', async () => {
    const { api, store } = await opened();
    const invalid: ProcessApi = {
      ...api,
      publishVersion: async () =>
        succeeded({ kind: 'invalid-graph', issues: [] }),
    };

    const outcome = await publishDraft(
      publication(invalid, store, NEW_DRAWING),
    );

    expect(outcome).toEqual({
      kind: 'refused',
      message: 'O desenho tem erros. Corrija-os para publicar.',
      issues: [],
    });
    expect(api.versionsOf('p-1')).toEqual([]);
  });

  it('devolve os problemas que o serviço achou no grafo, para a tela pô-los nos blocos', async () => {
    const { api, store } = await opened();
    const issue = {
      key: 'missing-end:n-1',
      code: 'missing-end',
      severity: 'error' as const,
      nodeId: 'n-1',
      message: 'Falta o Fim',
    };
    api.rejectNextPublication([issue]);

    const outcome = await publishDraft(publication(api, store, NEW_DRAWING));

    expect(outcome).toEqual({
      kind: 'refused',
      message: 'O desenho tem erros. Corrija-os para publicar.',
      issues: [issue],
    });
  });

  it('vira falha quando o rascunho não pode ser gravado, e a versão não é pedida', async () => {
    const { api, store } = await opened();
    api.failNext('saveDraft', failed({ kind: 'network' }));

    const outcome = await publishDraft(publication(api, store, NEW_DRAWING));

    expect(outcome).toEqual({ kind: 'failed' });
    expect(api.calls).not.toContain('publishVersion:p-1');
  });

  it('vira falha quando o serviço não responde ao pedido da versão', async () => {
    const { api, store } = await opened();
    api.failNext('publishVersion', failed({ kind: 'timeout' }));

    const outcome = await publishDraft(publication(api, store, NEW_DRAWING));

    expect(outcome).toEqual({ kind: 'failed' });
  });
});

describe('createPublishKeys', () => {
  it('repete a chave para a mesma revisão e muda para outra', () => {
    const keys = createPublishKeys();

    expect(keys('r-1')).toBe(keys('r-1'));
    expect(keys('r-2')).not.toBe(keys('r-1'));
  });
});

describe('publishBlocker', () => {
  const latest = (version: number) => ({
    version,
    sourceRevision: `r-${version}`,
    documentText: `documento v${version}`,
  });

  it('pede para corrigir o erro', () => {
    expect(
      publishBlocker({
        errors: 1,
        validating: false,
        text: 'x',
        latest: undefined,
      }),
    ).toBe('Corrija o erro do processo para publicar.');
  });

  it('conta os erros no plural', () => {
    expect(
      publishBlocker({
        errors: 3,
        validating: false,
        text: 'x',
        latest: undefined,
      }),
    ).toBe('Corrija os 3 erros do processo para publicar.');
  });

  it('explica que não há o que publicar desde a última versão', () => {
    expect(
      publishBlocker({
        errors: 0,
        validating: false,
        text: 'documento v2',
        latest: latest(2),
      }),
    ).toBe('Não há alterações desde a versão 2.');
  });

  it('libera a publicação do processo sem erro e com alteração', () => {
    expect(
      publishBlocker({
        errors: 0,
        validating: false,
        text: 'novo',
        latest: latest(1),
      }),
    ).toBeNull();
    expect(
      publishBlocker({
        errors: 0,
        validating: false,
        text: 'novo',
        latest: undefined,
      }),
    ).toBeNull();
  });

  it('espera a validação do desenho atual, mesmo com erros da anterior', () => {
    expect(
      publishBlocker({
        errors: 2,
        validating: true,
        text: 'novo',
        latest: undefined,
      }),
    ).toBe('Validando o processo…');
  });
});
