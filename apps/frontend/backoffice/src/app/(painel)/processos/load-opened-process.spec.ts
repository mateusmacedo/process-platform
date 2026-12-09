import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { loadOpenedProcess } from './load-opened-process';

const WORKSPACE_ID = 'w-1';
const DRAWING = { version: 2, marca: 'desenho' };

function seeded() {
  return fakeProcessApi([
    { name: 'Compras', document: DRAWING },
    {
      name: 'Vendas',
      document: DRAWING,
      versions: [{}, { active: false }, {}],
    },
    { name: 'Rascunho', document: DRAWING },
    { name: 'Antigo', document: DRAWING, versions: [{ active: false }] },
  ]);
}

function load(api: ReturnType<typeof seeded>, processId = 'p-1') {
  const summaries = api.summaries();
  return loadOpenedProcess({
    api,
    workspaceId: WORKSPACE_ID,
    process: summaries.find((item) => item.id === processId) ?? summaries[0],
    others: summaries.filter((item) => item.id !== processId),
    onConflict: vi.fn(),
    onSaved: vi.fn(),
  });
}

describe('loadOpenedProcess', () => {
  it('abre com o rascunho do processo, sem última versão quando ele não foi publicado', async () => {
    const opened = await load(seeded());

    expect(opened.kind).toBe('ready');
    if (opened.kind !== 'ready') {
      return;
    }
    expect(opened.latest).toBeUndefined();
    expect(JSON.parse(opened.store.load() ?? '')).toEqual(DRAWING);
  });

  it('lê a última versão publicada, com o id da revisão de origem e o desenho dela', async () => {
    const opened = await load(seeded(), 'p-2');

    expect(opened).toMatchObject({
      kind: 'ready',
      latest: { version: 3, sourceRevision: 'r-3' },
    });
  });

  it('oferece as versões ativas de cada outro processo publicado, e só delas', async () => {
    const api = seeded();

    const opened = await load(api);

    expect(opened).toMatchObject({
      kind: 'ready',
      callable: {
        processes: [{ definitionId: 'p-2', name: 'Vendas', versions: [1, 3] }],
      },
    });
    expect(api.calls).toContain('listVersions:p-2');
    expect(api.calls).not.toContain('listVersions:p-3');
    expect(api.calls.some((call) => call.startsWith('readVersion'))).toBe(
      false,
    );
  });

  it('lê o desenho da versão escolhida só quando a pessoa a escolhe', async () => {
    const api = seeded();
    const opened = await load(api);
    if (opened.kind !== 'ready') {
      throw new Error('Abertura esperada.');
    }

    const reading = await opened.callable.readVersion({
      definitionId: 'p-2',
      version: 3,
    });

    expect(api.calls).toContain('readVersion:p-2@3');
    expect(reading.kind).toBe('ready');
    expect(
      reading.kind === 'ready' && JSON.parse(reading.documentText),
    ).toEqual(DRAWING);
  });

  it('devolve a mensagem do serviço quando a versão escolhida não pode ser lida', async () => {
    const api = seeded();
    const opened = await load(api);
    if (opened.kind !== 'ready') {
      throw new Error('Abertura esperada.');
    }
    api.failNext('readVersion', failed({ kind: 'timeout' }));

    const reading = await opened.callable.readVersion({
      definitionId: 'p-2',
      version: 1,
    });

    expect(reading).toEqual({
      kind: 'failed',
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
  });

  it('deixa de fora o processo cuja lista de versões não pode ser lida, sem falhar a abertura', async () => {
    const api = seeded();
    api.failNext('listVersions', failed({ kind: 'network' }));

    const opened = await load(api);

    expect(opened).toMatchObject({
      kind: 'ready',
      callable: { processes: [] },
    });
  });

  it('segue sem a última versão quando a leitura dela falha', async () => {
    const api = seeded();
    api.failNext('readVersion', failed({ kind: 'network' }));

    const opened = await load(api, 'p-2');

    expect(opened).toMatchObject({ kind: 'ready' });
    expect(opened.kind === 'ready' && opened.latest).toBeUndefined();
  });

  it('falha com a mensagem do serviço quando o rascunho não pode ser lido', async () => {
    const api = seeded();
    api.failNext('readDraft', failed({ kind: 'timeout' }));

    expect(await load(api)).toEqual({
      kind: 'failed',
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
  });
});
