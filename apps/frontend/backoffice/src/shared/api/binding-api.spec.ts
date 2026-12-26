import { apiResponse, clientAnswering } from './api-test-kit';
import { createBindingApi } from './binding-api';

const ON_BOARD = { workspaceId: 'ws 1', boardId: 'b-1' };

const BINDING_BODY = {
  bindingKey: 'contract-review',
  version: 2,
  trigger: {
    event: 'card.enteredColumn',
    origin: 'human',
    columnId: 'c-todo',
    cardTypeMatch: 'catalog',
    cardTypeId: 'type-1',
  },
  processId: 'p-1',
  processVersion: 3,
  milestones: [{ milestone: 'Em análise', columnId: 'c-doing' }],
  guardedColumnIds: ['c-done'],
  manualColumnChangesDuringRun: 'blocked',
  activatedBy: 'person-1',
  activatedAt: '2026-12-10T12:00:00Z',
};

describe('createBindingApi', () => {
  it('lê os vínculos do quadro pelo BFF; o vínculo sem a opção da coluna cheia passa do limite', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [BINDING_BODY] } }),
    );

    const result = await createBindingApi(client).listBindings(ON_BOARD);

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/ws%201/boards/b-1/bindings',
    });
    expect(result).toEqual({
      ok: true,
      value: [
        {
          bindingKey: 'contract-review',
          version: 2,
          trigger: {
            kind: 'column',
            columnId: 'c-todo',
            cardTypeMatch: 'catalog',
            cardTypeId: 'type-1',
          },
          processId: 'p-1',
          processVersion: 3,
          milestones: [{ milestone: 'Em análise', columnId: 'c-doing' }],
          guardedColumnIds: ['c-done'],
          manualColumnChangesDuringRun: 'blocked',
          onAutomatedMoveAtCapacity: 'exceed',
          activatedBy: 'person-1',
          activatedAt: '2026-12-10T12:00:00Z',
        },
      ],
    });
  });

  it('lê a opção de esperar a vaga quando a coluna do marco estiver cheia', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [{ ...BINDING_BODY, onAutomatedMoveAtCapacity: 'wait' }],
        },
      }),
    );

    const result = await createBindingApi(client).listBindings(ON_BOARD);

    expect(result.ok && result.value[0]?.onAutomatedMoveAtCapacity).toBe(
      'wait',
    );
  });

  it.each([
    ['o movimento manual', { manualColumnChangesDuringRun: 'x' }],
    ['a opção da coluna cheia', { onAutomatedMoveAtCapacity: 'x' }],
  ])(
    'recusa como inesperada a lista com um vínculo fora do contrato em %s',
    async (_caso, change) => {
      const { client } = clientAnswering(() =>
        apiResponse({ body: { items: [{ ...BINDING_BODY, ...change }] } }),
      );

      const result = await createBindingApi(client).listBindings(ON_BOARD);

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    },
  );

  it('ativa o vínculo com PUT, a chave da intenção, a versão lida no If-Match e o corpo do contrato', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: BINDING_BODY, revision: 2 }),
    );

    const result = await createBindingApi(client).activateBinding({
      ...ON_BOARD,
      bindingKey: 'contract-review',
      idempotencyKey: 'key-1',
      revision: 1,
      trigger: 'column',
      triggerColumnId: 'c-todo',
      cardTypeMatch: 'any',
      processId: 'p-1',
      processVersion: 3,
      milestones: [{ milestone: 'Em análise', columnId: 'c-doing' }],
      guardedColumnIds: [],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'PUT',
      url: '/panel-api/v1/workspaces/ws%201/boards/b-1/bindings/contract-review',
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(sent.headers['if-match']).toBe('"1"');
    expect(sent.body).toEqual({
      trigger: 'column',
      triggerColumnId: 'c-todo',
      cardTypeMatch: 'any',
      processId: 'p-1',
      processVersion: 3,
      milestones: [{ milestone: 'Em análise', columnId: 'c-doing' }],
      guardedColumnIds: [],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    });
    expect(result).toMatchObject({ ok: true, value: { version: 2 } });
  });

  it('devolve o 422 binding_invalid com os campos recusados', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 422,
        body: {
          error: {
            code: 'binding_invalid',
            message:
              'O vínculo não pode ser ativado: confira os campos recusados.',
            fields: [
              {
                name: 'processVersion',
                message: 'A versão 3 do processo não está publicada.',
              },
            ],
          },
        },
      }),
    );

    const result = await createBindingApi(client).activateBinding({
      ...ON_BOARD,
      bindingKey: 'contract-review',
      idempotencyKey: 'key-1',
      revision: 0,
      trigger: 'column',
      triggerColumnId: 'c-todo',
      cardTypeMatch: 'any',
      processId: 'p-1',
      processVersion: 3,
      milestones: [],
      guardedColumnIds: [],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    });

    expect(result).toMatchObject({
      ok: false,
      error: {
        status: 422,
        problem: {
          type: 'binding_invalid',
          fields: [
            {
              name: 'processVersion',
              message: 'A versão 3 do processo não está publicada.',
            },
          ],
        },
      },
    });
  });

  it('remove o vínculo com DELETE, a chave da intenção e a versão lida no If-Match', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        body: { ...BINDING_BODY, version: 3, active: false },
        revision: 3,
      }),
    );

    const result = await createBindingApi(client).removeBinding({
      ...ON_BOARD,
      bindingKey: 'contract-review',
      idempotencyKey: 'key-2',
      revision: 2,
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'DELETE',
      url: '/panel-api/v1/workspaces/ws%201/boards/b-1/bindings/contract-review',
    });
    expect(sent.headers['idempotency-key']).toBe('key-2');
    expect(sent.headers['if-match']).toBe('"2"');
    expect(sent.body).toBeUndefined();
    expect(result).toMatchObject({ ok: true, value: { version: 3 } });
  });

  it('ativa o vínculo por evento sem Início nem tipo de cartão, e o por coluna com o Início escolhido', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: BINDING_BODY, revision: 2 }),
    );
    const common = {
      ...ON_BOARD,
      bindingKey: 'compras',
      idempotencyKey: 'key-1',
      revision: 0,
      triggerColumnId: 'c-todo',
      processId: 'p-1',
      processVersion: 3,
      milestones: [],
      guardedColumnIds: [],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    } as const;
    const api = createBindingApi(client);

    await api.activateBinding({ ...common, trigger: 'event' });
    expect(lastSent().body).toEqual({
      trigger: 'event',
      triggerColumnId: 'c-todo',
      processId: 'p-1',
      processVersion: 3,
      milestones: [],
      guardedColumnIds: [],
      manualColumnChangesDuringRun: 'allowed',
      onAutomatedMoveAtCapacity: 'wait',
    });

    await api.activateBinding({
      ...common,
      trigger: 'column',
      startNodeId: 'balcao',
      cardTypeMatch: 'any',
    });
    expect(lastSent().body).toMatchObject({
      trigger: 'column',
      startNodeId: 'balcao',
      cardTypeMatch: 'any',
    });
  });
});
