import { apiResponse, clientAnswering, sentRequest } from './api-test-kit';
import { createHttpClient } from './http-client';
import { createProcessApi } from './process-api';

const WORKSPACE = 'w-1';
const BASE = '/panel-api/v1/workspaces/w-1';

const SUMMARY = {
  id: 'p-1',
  name: 'Pedido de compra',
  description: null,
  archived: false,
  draftRevision: { id: 'r-1', number: 1 },
  lastVersion: null,
  updatedAt: '2026-12-01T10:00:00.000Z',
  revision: 1,
};

const DRAFT = {
  revision: {
    id: 'r-2',
    number: 2,
    author: 'Ana',
    at: '2026-12-01T10:05:00.000Z',
  },
  document: { version: 2, lanes: [], graph: { nodes: [], edges: [] } },
};

const VERSION = {
  number: 1,
  hash: 'abc',
  sourceRevision: 'r-2',
  author: 'Ana',
  at: '2026-12-01T10:10:00.000Z',
  active: true,
};

function apiAnswering(response: () => Response) {
  const answering = clientAnswering(response);
  return { ...answering, api: createProcessApi(answering.client) };
}

describe('createProcessApi: definições', () => {
  it('lista os processos em uso, com o cursor da página', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [SUMMARY], nextCursor: 'c-2' } }),
    );

    const page = await api.listProcesses({
      workspaceId: WORKSPACE,
      archived: false,
      cursor: 'c-1',
    });

    expect(lastSent().url).toBe(`${BASE}/processes?archived=false&cursor=c-1`);
    expect(page).toEqual({
      ok: true,
      value: { items: [SUMMARY], nextCursor: 'c-2' },
    });
  });

  it('lista os arquivados, sem cursor na última página', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await api.listProcesses({ workspaceId: WORKSPACE, archived: true });

    expect(lastSent().url).toBe(`${BASE}/processes?archived=true`);
  });

  it('recusa a lista com um item fora do contrato', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({ body: { items: [{ id: 'p-1' }], nextCursor: null } }),
    );

    const page = await api.listProcesses({
      workspaceId: WORKSPACE,
      archived: false,
    });

    expect(page).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('cria o processo com o desenho que ele tem ao nascer', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ status: 201, body: SUMMARY }),
    );
    const document = { version: 2 };

    const created = await api.createProcess({
      workspaceId: WORKSPACE,
      name: 'Pedido de compra',
      document,
      idempotencyKey: 'k-1',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes`,
      method: 'POST',
      headers: { 'idempotency-key': 'k-1' },
      body: { name: 'Pedido de compra', document },
    });
    expect(created).toEqual({ ok: true, value: SUMMARY });
  });

  it('renomeia e descreve com a revisão da definição em If-Match', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: SUMMARY }),
    );

    await api.changeProcess({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      name: 'Compras',
      description: 'Pedidos',
      revision: 4,
      idempotencyKey: 'k-2',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1`,
      method: 'PATCH',
      headers: { 'if-match': '"4"', 'idempotency-key': 'k-2' },
      body: { name: 'Compras', description: 'Pedidos' },
    });
  });

  it('arquiva e restaura com a revisão da definição em If-Match', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: SUMMARY }),
    );
    const on = {
      workspaceId: WORKSPACE,
      processId: 'p-1',
      revision: 5,
      idempotencyKey: 'k-3',
    };

    await api.archiveProcess(on);
    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/archive`,
      method: 'POST',
      headers: { 'if-match': '"5"', 'idempotency-key': 'k-3' },
    });

    await api.restoreProcess(on);
    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/restore`,
      method: 'POST',
      headers: { 'if-match': '"5"', 'idempotency-key': 'k-3' },
    });
  });

  it('duplica com a chave da intenção', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ status: 201, body: SUMMARY }),
    );

    await api.duplicateProcess({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      idempotencyKey: 'k-1',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/duplicates`,
      method: 'POST',
      headers: { 'idempotency-key': 'k-1' },
    });
  });

  it('devolve o 409 name_taken com o code que a tela traduz', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'name_taken', message: 'Nome em uso' } },
      }),
    );

    const created = await api.createProcess({
      workspaceId: WORKSPACE,
      name: 'Compras',
      document: {},
      idempotencyKey: 'k-1',
    });

    expect(created).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'name_taken' } },
    });
  });

  it('codifica o id do processo no caminho', async () => {
    const { api, lastSent } = apiAnswering(() => apiResponse({ body: DRAFT }));

    await api.readDraft({ workspaceId: WORKSPACE, processId: 'a/b' });

    expect(lastSent().url).toBe(`${BASE}/processes/a%2Fb/draft`);
  });
});

describe('createProcessApi: rascunho', () => {
  it('lê o rascunho com a revisão e o documento', async () => {
    const { api, lastSent } = apiAnswering(() => apiResponse({ body: DRAFT }));

    const draft = await api.readDraft({
      workspaceId: WORKSPACE,
      processId: 'p-1',
    });

    expect(lastSent().url).toBe(`${BASE}/processes/p-1/draft`);
    expect(draft).toEqual({ ok: true, value: DRAFT });
  });

  it('grava o rascunho com o id da revisão lida em If-Match', async () => {
    const { api, lastSent } = apiAnswering(() => apiResponse({ body: DRAFT }));

    const saved = await api.saveDraft({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document: DRAFT.document,
      revisionId: 'r-1',
      idempotencyKey: 'k-4',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/draft`,
      method: 'PUT',
      headers: { 'if-match': '"r-1"', 'idempotency-key': 'k-4' },
      body: { document: DRAFT.document },
    });
    expect(saved).toEqual({ ok: true, value: { kind: 'saved', draft: DRAFT } });
  });

  it('entrega o 412 como valor, com o rascunho corrente que o serviço tem', async () => {
    const answers = [
      apiResponse({
        status: 412,
        body: { error: { code: 'precondition_failed', message: 'x' } },
      }),
      apiResponse({ body: DRAFT }),
    ];
    const fetchMock = vi.fn<typeof fetch>(
      async () => answers.shift() as Response,
    );
    const api = createProcessApi(
      createHttpClient({ baseUrl: '/panel-api', fetch: fetchMock }),
    );

    const saved = await api.saveDraft({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document: {},
      revisionId: 'r-1',
      idempotencyKey: 'k-4',
    });

    expect(saved).toEqual({
      ok: true,
      value: { kind: 'stale', current: DRAFT },
    });
    expect(
      fetchMock.mock.calls.map((call) => sentRequest(call).method),
    ).toEqual(['PUT', 'GET']);
  });

  it('deixa passar o 428 e as falhas que não são de revisão', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        status: 428,
        body: { error: { code: 'precondition_required', message: 'x' } },
      }),
    );

    const saved = await api.saveDraft({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document: {},
      revisionId: 'r-1',
      idempotencyKey: 'k-4',
    });

    expect(saved).toMatchObject({
      ok: false,
      error: { status: 428, problem: { type: 'precondition_required' } },
    });
  });

  it('lista as revisões do rascunho', async () => {
    const revision = { ...DRAFT.revision, hash: 'h-2' };
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [revision] } }),
    );

    const revisions = await api.listRevisions({
      workspaceId: WORKSPACE,
      processId: 'p-1',
    });

    expect(lastSent().url).toBe(`${BASE}/processes/p-1/draft/revisions`);
    expect(revisions).toEqual({ ok: true, value: [revision] });
  });
});

describe('createProcessApi: catálogo de nós, validação e comparação', () => {
  it('lê o catálogo de nós com as portas e os campos', async () => {
    const type = {
      kind: 'task',
      inputLimit: null,
      outputMode: 'single',
      ports: [{ id: 'out', direction: 'out' }],
      fields: [{ name: 'label', type: 'text', required: true }],
      eventDefinitionTypes: ['signal'],
      messageFlowSide: 'both',
    };
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [type] } }),
    );

    const types = await api.listNodeTypes({ workspaceId: WORKSPACE });

    expect(lastSent().url).toBe(`${BASE}/node-types`);
    expect(types).toEqual({ ok: true, value: [type] });
  });

  it('deixa sem lado de fluxo de mensagem o nó cujo lado falta ou não é conhecido', async () => {
    const type = { kind: 'task', inputLimit: 1, outputMode: 'single' };
    const { api } = apiAnswering(() =>
      apiResponse({
        body: { items: [type, { ...type, messageFlowSide: 'left' }] },
      }),
    );

    const types = await api.listNodeTypes({ workspaceId: WORKSPACE });

    expect(types).toMatchObject({
      ok: true,
      value: [{ messageFlowSide: undefined }, { messageFlowSide: undefined }],
    });
  });

  it.each([
    { sent: null, read: null },
    { sent: 1, read: 1 },
    { sent: undefined, read: undefined },
    { sent: -1, read: undefined },
  ])(
    'lê o limite de ligações da saída $sent do catálogo como $read',
    async ({ sent, read }) => {
      const type = { kind: 'task', inputLimit: 1, outputMode: 'single' };
      const { api } = apiAnswering(() =>
        apiResponse({ body: { items: [{ ...type, outputLimit: sent }] } }),
      );

      const types = await api.listNodeTypes({ workspaceId: WORKSPACE });

      expect(types).toMatchObject({ ok: true, value: [{ outputLimit: read }] });
    },
  );

  it('valida o grafo em edição e devolve as issues e as de cada subprocesso', async () => {
    const issue = {
      key: 'missing_end:n-1',
      code: 'missing_end',
      severity: 'error',
      nodeId: 'n-1',
      message: 'Falta o fim',
    };
    const inner = {
      key: 'empty_label:n-3:f-1',
      code: 'empty_label',
      severity: 'warning',
      nodeId: 'n-3',
      itemId: 'f-1',
      message: 'Campo sem título',
    };
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({
        body: {
          issues: [issue],
          levels: [{ path: ['n-2'], issues: [inner] }],
        },
      }),
    );

    const validation = await api.validateDocument({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document: DRAFT.document,
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/validations`,
      method: 'POST',
      body: { document: DRAFT.document },
    });
    expect(validation).toEqual({
      ok: true,
      value: {
        issues: [issue],
        levels: [{ path: ['n-2'], issues: [inner] }],
      },
    });
  });

  it('compõe a chave da issue quando o serviço não a manda', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        body: {
          issues: [
            {
              code: 'bad_rule',
              severity: 'error',
              nodeId: 'n-1',
              itemId: 'b-1',
              message: 'Regra inválida',
            },
          ],
        },
      }),
    );

    const validation = await api.validateDocument({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document: DRAFT.document,
    });

    expect(validation).toMatchObject({
      ok: true,
      value: {
        issues: [{ key: 'bad_rule:n-1:b-1' }],
        levels: [],
      },
    });
  });

  it('aceita os nomes do núcleo para o limite de entrada do catálogo', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        body: {
          items: [
            { kind: 'start', inputLimit: 'none', outputMode: 'single' },
            { kind: 'end', inputLimit: 'many', outputMode: 'none' },
            { kind: 'task', inputLimit: 'one', outputMode: 'single' },
          ],
        },
      }),
    );

    const types = await api.listNodeTypes({ workspaceId: WORKSPACE });

    expect(types).toMatchObject({
      ok: true,
      value: [
        { kind: 'start', inputLimit: 0 },
        { kind: 'end', inputLimit: null },
        { kind: 'task', inputLimit: 1 },
      ],
    });
  });

  it('compara o rascunho com uma versão', async () => {
    const comparison = {
      from: '1',
      to: 'draft',
      nodes: {
        added: ['n-2'],
        removed: [],
        changed: [{ nodeId: 'n-1', fields: ['label'] }],
      },
      edges: { added: [], removed: ['e-1'], changed: [] },
    };
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: comparison }),
    );

    const compared = await api.compareRevisions({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      from: '1',
      to: 'draft',
    });

    expect(lastSent().url).toBe(
      `${BASE}/processes/p-1/comparisons?from=1&to=draft`,
    );
    expect(compared).toEqual({
      ok: true,
      value: {
        from: '1',
        to: 'draft',
        nodes: {
          added: ['n-2'],
          removed: [],
          changed: [{ id: 'n-1', fields: ['label'] }],
        },
        edges: { added: [], removed: ['e-1'], changed: [] },
      },
    });
  });
});

describe('createProcessApi: versões', () => {
  it('lista as versões publicadas', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [VERSION] } }),
    );

    const versions = await api.listVersions({
      workspaceId: WORKSPACE,
      processId: 'p-1',
    });

    expect(lastSent().url).toBe(`${BASE}/processes/p-1/versions`);
    expect(versions).toEqual({ ok: true, value: [VERSION] });
  });

  it('lê uma versão com o grafo exato dela', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { ...VERSION, document: DRAFT.document } }),
    );

    const read = await api.readVersion({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      version: 1,
    });

    expect(lastSent().url).toBe(`${BASE}/processes/p-1/versions/1`);
    expect(read).toEqual({
      ok: true,
      value: { version: VERSION, document: DRAFT.document, operations: [] },
    });
  });

  describe('operações da versão', () => {
    const own = {
      path: ['cobrar'],
      nodeId: 'reservar',
      definitionId: null,
      interfaceRef: 'i-estoque',
      operationRef: 'o-reservar',
      chosen: true,
    };

    async function operationsOf(operations: unknown) {
      const { api } = apiAnswering(() =>
        apiResponse({
          body: { ...VERSION, document: DRAFT.document, operations },
        }),
      );
      const read = await api.readVersion({
        workspaceId: WORKSPACE,
        processId: 'p-1',
        version: 1,
      });
      return read.ok ? read.value.operations : undefined;
    }

    it('lê a do bloco e a da definição de evento', async () => {
      const contained = { ...own, definitionId: 'd-1', chosen: false };

      expect(await operationsOf([own, contained])).toEqual([own, contained]);
    });

    it.each([
      ['o item que não é objeto', 'o-reservar'],
      ['o caminho que não é lista', { ...own, path: 'cobrar' }],
      ['o caminho com id vazio', { ...own, path: [''] }],
      ['a falta do bloco', { ...own, nodeId: '' }],
      ['a falta da interface', { ...own, interfaceRef: undefined }],
      ['a falta da operação', { ...own, operationRef: undefined }],
    ])('mantém a versão legível com %s', async (_case, broken) => {
      expect(await operationsOf([own, broken])).toEqual([]);
    });
  });

  it('publica a revisão do rascunho com If-Match e a chave da intenção', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ status: 201, body: VERSION }),
    );

    const published = await api.publishVersion({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      revisionId: 'r-2',
      idempotencyKey: 'k-9',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/versions`,
      method: 'POST',
      headers: { 'if-match': '"r-2"', 'idempotency-key': 'k-9' },
    });
    expect(published).toEqual({
      ok: true,
      value: { kind: 'published', version: VERSION },
    });
  });

  it('entrega o 422 invalid_graph como valor, com as issues do grafo', async () => {
    const issue = {
      code: 'missing_end',
      nodeId: 'n-1',
      message: 'Falta o fim',
    };
    const { api } = apiAnswering(() =>
      apiResponse({
        status: 422,
        body: {
          error: {
            code: 'invalid_graph',
            message: 'O grafo tem erros',
            issues: [issue],
          },
        },
      }),
    );

    const published = await api.publishVersion({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      revisionId: 'r-2',
      idempotencyKey: 'k-9',
    });

    expect(published).toEqual({
      ok: true,
      value: {
        kind: 'invalid-graph',
        issues: [{ ...issue, key: 'missing_end:n-1', severity: 'error' }],
      },
    });
  });

  it('deixa passar o 409 revision_already_published e o 412', async () => {
    for (const [status, code] of [
      [409, 'revision_already_published'],
      [412, 'precondition_failed'],
    ] as const) {
      const { api } = apiAnswering(() =>
        apiResponse({ status, body: { error: { code, message: 'x' } } }),
      );

      const published = await api.publishVersion({
        workspaceId: WORKSPACE,
        processId: 'p-1',
        revisionId: 'r-2',
        idempotencyKey: 'k-9',
      });

      expect(published).toMatchObject({
        ok: false,
        error: { status, problem: { type: code } },
      });
    }
  });

  it('desativa uma versão', async () => {
    const { api, lastSent } = apiAnswering(() => apiResponse({ status: 204 }));

    const deactivated = await api.deactivateVersion({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      version: 2,
      idempotencyKey: 'k-5',
    });

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/versions/2/deactivation`,
      method: 'POST',
      headers: { 'idempotency-key': 'k-5' },
    });
    expect(deactivated).toEqual({ ok: true, value: undefined });
  });
});
