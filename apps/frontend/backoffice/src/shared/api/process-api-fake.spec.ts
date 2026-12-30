import { failed } from './api-result';
import { FAKE_DOCUMENT, fakeProcessApi } from './process-api-fake';

const WS = { workspaceId: 'w-1' };
const WRITING = { ...WS, idempotencyKey: 'k-1' };

function on(processId: string) {
  return { ...WRITING, processId };
}

describe('fakeProcessApi', () => {
  it('lista os processos em uso e os arquivados em listas separadas', async () => {
    const api = fakeProcessApi([{ name: 'A' }, { name: 'B', archived: true }]);

    const live = await api.listProcesses({ ...WS, archived: false });
    const archived = await api.listProcesses({ ...WS, archived: true });

    expect(live.ok && live.value.items.map((item) => item.name)).toEqual(['A']);
    expect(
      archived.ok && archived.value.items.map((item) => item.name),
    ).toEqual(['B']);
  });

  it('recusa o nome vazio e o nome repetido, sem diferenciar maiúsculas e contando arquivados', async () => {
    const api = fakeProcessApi([{ name: 'Compras', archived: true }]);

    const empty = await api.createProcess({
      ...WRITING,
      name: ' ',
      document: {},
    });
    const taken = await api.createProcess({
      ...WRITING,
      name: 'compras',
      document: {},
    });

    expect(empty).toMatchObject({ ok: false, error: { status: 400 } });
    expect(taken).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'name_taken' } },
    });
  });

  it('renomeia e descreve só com a revisão da definição lida', async () => {
    const api = fakeProcessApi([{ name: 'A' }, { name: 'B' }]);

    const stale = await api.changeProcess({
      ...on('p-1'),
      name: 'C',
      revision: 9,
    });
    const renamed = await api.changeProcess({
      ...on('p-1'),
      name: ' C ',
      description: ' Texto ',
      revision: 1,
    });
    const clash = await api.changeProcess({
      ...on('p-1'),
      name: 'b',
      revision: 2,
    });
    const cleared = await api.changeProcess({
      ...on('p-1'),
      description: '',
      revision: 2,
    });

    expect(stale).toMatchObject({ ok: false, error: { status: 412 } });
    expect(renamed).toMatchObject({
      ok: true,
      value: { name: 'C', description: 'Texto' },
    });
    expect(clash).toMatchObject({ ok: false, error: { status: 409 } });
    expect(cleared).toMatchObject({ ok: true, value: { description: null } });
  });

  it('arquiva e restaura trocando a revisão da definição', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);

    const archived = await api.archiveProcess({ ...on('p-1'), revision: 1 });
    const stale = await api.restoreProcess({ ...on('p-1'), revision: 1 });
    const restored = await api.restoreProcess({ ...on('p-1'), revision: 2 });

    expect(archived).toMatchObject({ ok: true, value: { archived: true } });
    expect(stale).toMatchObject({ ok: false, error: { status: 412 } });
    expect(restored).toMatchObject({ ok: true, value: { archived: false } });
  });

  it('duplica com o nome da cópia numerado e o rascunho copiado', async () => {
    const document = { version: 2, marca: 'x' };
    const api = fakeProcessApi([{ name: 'A', document }]);

    await api.duplicateProcess({ ...on('p-1'), idempotencyKey: 'k-1' });
    const second = await api.duplicateProcess({
      ...on('p-1'),
      idempotencyKey: 'k-2',
    });

    expect(api.summaries().map((item) => item.name)).toEqual([
      'A',
      'A (cópia 1)',
      'A (cópia 2)',
    ]);
    expect(second.ok && api.draftOf(second.value.id)?.document).toEqual(
      document,
    );
  });

  it('grava revisões do rascunho e devolve a corrente quando a lida é velha', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);

    const saved = await api.saveDraft({
      ...on('p-1'),
      document: { versao: 2 },
      revisionId: 'r-1',
    });
    const stale = await api.saveDraft({
      ...on('p-1'),
      document: { versao: 3 },
      revisionId: 'r-1',
    });
    const revisions = await api.listRevisions(on('p-1'));

    expect(saved).toMatchObject({
      ok: true,
      value: { kind: 'saved', draft: { revision: { id: 'r-2' } } },
    });
    expect(stale).toMatchObject({
      ok: true,
      value: { kind: 'stale', current: { revision: { id: 'r-2' } } },
    });
    expect(revisions.ok && revisions.value).toHaveLength(1);
  });

  it('publica a revisão e recusa a revisão velha e a repetida', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    const publication = { ...on('p-1'), idempotencyKey: 'k-1' };

    const stale = await api.publishVersion({
      ...publication,
      revisionId: 'r-0',
    });
    const published = await api.publishVersion({
      ...publication,
      revisionId: 'r-1',
    });
    const repeated = await api.publishVersion({
      ...publication,
      revisionId: 'r-1',
    });

    expect(stale).toMatchObject({ ok: false, error: { status: 412 } });
    expect(published).toMatchObject({
      ok: true,
      value: { kind: 'published', version: { number: 1 } },
    });
    expect(repeated).toMatchObject({ ok: false, error: { status: 409 } });
    expect(api.summaries()[0]?.lastVersion).toBe(1);
  });

  it('lê e desativa as versões publicadas', async () => {
    const api = fakeProcessApi([{ name: 'A', versions: [{}, {}] }]);

    const listed = await api.listVersions(on('p-1'));
    const read = await api.readVersion({ ...on('p-1'), version: 2 });
    const missing = await api.readVersion({ ...on('p-1'), version: 3 });
    await api.deactivateVersion({ ...on('p-1'), version: 2 });
    const missingDeactivation = await api.deactivateVersion({
      ...on('p-1'),
      version: 3,
    });

    expect(listed.ok && listed.value.map((item) => item.number)).toEqual([
      1, 2,
    ]);
    expect(read).toMatchObject({
      ok: true,
      value: { document: FAKE_DOCUMENT },
    });
    expect(missing).toMatchObject({ ok: false, error: { status: 404 } });
    expect(api.versionsOf('p-1').map((item) => item.active)).toEqual([
      true,
      false,
    ]);
    expect(missingDeactivation).toMatchObject({ ok: false });
  });

  it('responde 404 a um processo que não existe', async () => {
    const api = fakeProcessApi();

    const results = await Promise.all([
      api.readDraft(on('x')),
      api.listRevisions(on('x')),
      api.listVersions(on('x')),
      api.duplicateProcess({ ...on('x'), idempotencyKey: 'k' }),
      api.archiveProcess({ ...on('x'), revision: 1 }),
      api.changeProcess({ ...on('x'), name: 'a', revision: 1 }),
      api.saveDraft({ ...on('x'), document: {}, revisionId: 'r-1' }),
      api.publishVersion({
        ...on('x'),
        revisionId: 'r-1',
        idempotencyKey: 'k',
      }),
    ]);

    for (const result of results) {
      expect(result).toMatchObject({ ok: false, error: { status: 404 } });
    }
  });

  it('falha a próxima chamada da operação pedida e registra as chamadas', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    api.failNext('readDraft', failed({ kind: 'network' }));

    const failure = await api.readDraft(on('p-1'));
    const normal = await api.readDraft(on('p-1'));

    expect(failure).toMatchObject({ ok: false, error: { kind: 'network' } });
    expect(normal.ok).toBe(true);
    expect(api.calls).toEqual(['readDraft:p-1', 'readDraft:p-1']);
  });

  it('tira um processo do serviço, e ignora o que não está nele', () => {
    const api = fakeProcessApi([{ name: 'A' }, { name: 'B' }]);

    api.drop('p-1');
    api.drop('x');

    expect(api.summaries().map((item) => item.name)).toEqual(['B']);
  });

  it('grava o rascunho como se outra pessoa o tivesse gravado', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);

    const elsewhere = api.writeElsewhere('p-1', { versao: 9 });

    expect(elsewhere.revision.id).toBe('r-2');
    expect(api.draftOf('p-1')?.document).toEqual({ versao: 9 });
    expect(() => api.writeElsewhere('x', {})).toThrow();
  });

  it('responde vazio ao catálogo de nós, à validação e à comparação', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);

    expect(await api.listNodeTypes(WS)).toEqual({ ok: true, value: [] });
    expect(await api.validateDocument({ ...on('p-1'), document: {} })).toEqual({
      ok: true,
      value: { issues: [], levels: [] },
    });
    expect(
      await api.compareRevisions({ ...on('p-1'), from: '1', to: 'draft' }),
    ).toMatchObject({ ok: true, value: { from: '1', to: 'draft' } });
  });

  it('responde à validação, ao catálogo e à comparação como o teste mandar', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    const issue = {
      key: 'missing-start',
      code: 'missing-start',
      severity: 'error' as const,
      message: 'Falta o Início',
    };
    api.respondValidation((document) => ({
      issues: document.version === 2 ? [issue] : [],
      levels: [],
    }));
    api.setNodeTypes([
      {
        kind: 'task',
        inputLimit: null,
        outputMode: 'single',
        ports: [],
        fields: [],
        eventDefinitionTypes: [],
      },
    ]);
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: { added: ['n-1'], removed: [], changed: [] },
      edges: { added: [], removed: [], changed: [] },
    }));

    expect(
      await api.validateDocument({ ...on('p-1'), document: { version: 2 } }),
    ).toEqual({ ok: true, value: { issues: [issue], levels: [] } });
    expect(await api.listNodeTypes(WS)).toMatchObject({
      ok: true,
      value: [{ kind: 'task' }],
    });
    expect(
      await api.compareRevisions({ ...on('p-1'), from: '1', to: 'draft' }),
    ).toMatchObject({ ok: true, value: { nodes: { added: ['n-1'] } } });
  });

  it('responde à simulação como o teste mandar e, sem resposta, diz que o desenho não começa', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    const run = { ...on('p-1'), document: {}, input: {}, answers: [] };

    expect(await api.simulateProcess(run)).toMatchObject({
      ok: true,
      value: { status: 'not-started', applied: 0 },
    });

    api.respondSimulation((asked) => ({
      status: 'running',
      outcome: null,
      applied: asked.answers.length,
      trail: [{ type: 'process-started' }],
      open: [],
      states: new Map(),
      takenExits: new Set(),
      issues: [],
      correlations: [],
    }));

    expect(await api.simulateProcess(run)).toMatchObject({
      ok: true,
      value: { status: 'running', trail: [{ type: 'process-started' }] },
    });
    expect(api.calls).toEqual(['simulateProcess:p-1', 'simulateProcess:p-1']);
  });

  it('não simula processo que o serviço não tem e deixa a falha pedida passar', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    const run = { document: {}, input: {}, answers: [] };

    expect(await api.simulateProcess({ ...on('p-9'), ...run })).toMatchObject({
      ok: false,
      error: { status: 404 },
    });

    api.failNext('simulateProcess', failed({ kind: 'network' }));

    expect(await api.simulateProcess({ ...on('p-1'), ...run })).toMatchObject({
      ok: false,
      error: { kind: 'network' },
    });
  });

  it('recusa só a próxima publicação com o grafo e os problemas dados', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    const issue = {
      key: 'missing-end:n-1',
      code: 'missing-end',
      severity: 'error' as const,
      nodeId: 'n-1',
      message: 'Falta o Fim',
    };
    api.rejectNextPublication([issue]);

    const refused = await api.publishVersion({
      ...on('p-1'),
      revisionId: 'r-1',
      idempotencyKey: 'k-1',
    });
    const accepted = await api.publishVersion({
      ...on('p-1'),
      revisionId: 'r-1',
      idempotencyKey: 'k-1',
    });

    expect(refused).toEqual({
      ok: true,
      value: { kind: 'invalid-graph', issues: [issue] },
    });
    expect(accepted).toMatchObject({
      ok: true,
      value: { kind: 'published' },
    });
  });
});
