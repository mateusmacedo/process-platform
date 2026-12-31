import { failed } from './api-result';
import { apiResponse, clientAnswering } from './api-test-kit';
import { createTaskApi } from './task-api';
import { PURCHASE_DATA } from './task-brief-test-kit';
import { ANY_MEMBER } from './task-candidates-contract';
import { refusedPeopleOf, taskErrorMessage } from './task-errors';

const TASK_BODY = {
  taskId: 'run-1.a-1',
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  step: 'step-1',
  stepName: 'Escolher fornecedor',
  state: 'open',
  nodeKind: 'timer',
  resolution: 'choose',
  choices: [{ id: 'x-1', name: 'Fornecedor A' }],
  exceptions: [{ id: 'e-1', name: 'Prazo' }],
  fields: [
    {
      id: 'f-1',
      label: 'Fornecedor',
      type: 'choice',
      required: true,
      options: ['A', 'B'],
    },
    { id: 'f-2', label: 'Valor', type: 'number', required: false },
  ],
  initialValues: { 'f-2': '1000' },
  decision: null,
  openedAt: '2026-12-10T09:30:00Z',
  candidates: [{ kind: 'anyone', id: null }],
  eligible: true,
  priority: 5,
  activityState: 'active',
  actualOwner: null,
  revision: 7,
};

const LIST_FIELDS = [
  {
    id: 'f-3',
    label: 'Quantidades',
    type: 'list',
    itemType: 'number',
    required: true,
  },
  {
    id: 'f-5',
    label: 'Texto',
    type: 'text',
    itemType: 'date',
    required: false,
  },
];

describe('createTaskApi', () => {
  it('lê o campo recusado no corpo de erro do serviço', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 422,
        body: {
          error: {
            code: 'field_check_refused',
            message: 'CNPJ não encontrado.',
            fields: [{ name: 'f-1', message: 'CNPJ não encontrado.' }],
          },
        },
      }),
    );

    const result = await createTaskApi(client).decideTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'k-1',
      action: 'complete',
    });

    expect(result.ok ? null : result.error.problem).toMatchObject({
      type: 'field_check_refused',
      title: 'CNPJ não encontrado.',
      fields: [{ name: 'f-1' }],
    });
  });

  it('pede a conferência de um campo, sem chave de intenção', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { result: 'refused', message: 'Não encontrado.' } }),
    );

    const result = await createTaskApi(client).checkField({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      fieldId: 'f-1',
      value: '123',
      idempotencyKey: 'intent-check',
    });

    expect(result).toEqual({
      ok: true,
      value: { result: 'refused', message: 'Não encontrado.' },
    });
    expect(lastSent().url).toContain('/tasks/run-1.a-1/field-checks');
    expect(lastSent().headers['idempotency-key']).toBe('intent-check');
  });

  it('lê a conferência do campo de texto e os campos não conferidos', async () => {
    const check = {
      connectionId: 'conn-1',
      path: '/cnpj/{valor}',
      message: 'CNPJ não encontrado.',
      whenUnavailable: 'allow',
    };
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...TASK_BODY,
          fields: [
            { id: 'f-1', label: 'CNPJ', type: 'text', check },
            { id: 'f-2', label: 'Valor', type: 'number', check },
          ],
          decision: {
            action: 'complete',
            values: {},
            uncheckedFields: ['f-1'],
          },
        },
      }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    if (!result.ok) {
      throw new Error('leitura recusada');
    }
    expect(result.value.fields.map((field) => field.check)).toEqual([
      check,
      undefined,
    ]);
    expect(result.value.decision?.uncheckedFields).toEqual(['f-1']);
  });

  it('lê uma página das tarefas abertas de um quadro, com o cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [TASK_BODY], nextCursor: 'abc' } }),
    );

    const result = await createTaskApi(client).listTasks({
      workspaceId: 'w-1',
      state: 'open',
      boardId: 'b-1',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/tasks?state=open&boardId=b-1&cursor=xyz',
    });
    expect(result).toMatchObject({
      ok: true,
      value: {
        nextCursor: 'abc',
        items: [
          {
            taskId: 'run-1.a-1',
            nodeKind: 'timer',
            resolution: 'choose',
            fields: [
              {
                id: 'f-1',
                type: 'choice',
                required: true,
                options: ['A', 'B'],
              },
              { id: 'f-2', type: 'number', required: false },
            ],
            initialValues: { 'f-2': '1000' },
            decision: null,
          },
        ],
      },
    });
  });

  it('lê o workspace inteiro sem filtro na consulta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await createTaskApi(client).listTasks({ workspaceId: 'w-1' });

    expect(lastSent().url).toBe('/panel-api/v1/workspaces/w-1/tasks');
  });

  it('recusa como inesperada a página com uma tarefa fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { items: [{ ...TASK_BODY, state: 'perdida' }] } }),
    );

    const result = await createTaskApi(client).listTasks({
      workspaceId: 'w-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('decide com POST, a chave da intenção e o taskId inteiro no caminho', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 202,
        body: {
          taskId: 'run-1.a-1',
          state: 'decided',
          delivery: 'pending',
          decision: {
            action: 'choose',
            exits: ['x-1'],
            values: {
              'f-1': 'A',
              'f-2': 10.5,
              'f-3': true,
              'f-4': null,
              'f-5': {},
              'f-6': ['a', 2],
              'f-7': ['a', {}],
            },
            note: null,
            exception: null,
            decidedBy: 'person-1',
            decidedAt: '2026-12-10T12:00:00Z',
          },
        },
      }),
    );

    const result = await createTaskApi(client).decideTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-1',
      action: 'choose',
      exits: ['x-1'],
      values: { 'f-1': 'A', 'f-6': ['a', 2] },
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/decisions',
      body: {
        action: 'choose',
        exits: ['x-1'],
        values: { 'f-1': 'A', 'f-6': ['a', 2] },
      },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({
      ok: true,
      value: {
        taskId: 'run-1.a-1',
        decision: {
          action: 'choose',
          values: {
            'f-1': 'A',
            'f-2': 10.5,
            'f-3': true,
            'f-4': null,
            'f-6': ['a', 2],
          },
        },
      },
    });
    expect(result.ok && result.value.decision.values).not.toHaveProperty('f-7');
  });

  it('lê a lista de valores com o tipo dos itens e as linhas iniciais, e só ela leva o tipo dos itens', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...TASK_BODY,
          fields: LIST_FIELDS,
          initialValues: { 'f-3': ['1', 2] },
        },
      }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result.ok && result.value.fields).toEqual([
      {
        id: 'f-3',
        label: 'Quantidades',
        type: 'list',
        itemType: 'number',
        required: true,
      },
      { id: 'f-5', label: 'Texto', type: 'text', required: false },
    ]);
    expect(result.ok && result.value.initialValues).toEqual({
      'f-3': ['1', '2'],
    });
  });

  it('recusa como inesperada a tarefa com uma lista de valores sem o tipo dos itens', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...TASK_BODY,
          fields: [{ id: 'f-4', label: 'Sem tipo', type: 'list' }],
        },
      }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('lê o tipo "para cada" e o item da tarefa, e deixa de fora o item fora do formato', async () => {
    const bodies = [
      { ...TASK_BODY, nodeKind: 'for-each', item: { index: 1, value: 'B' } },
      { ...TASK_BODY, nodeKind: 'for-each', item: { index: -1, value: 'B' } },
      { ...TASK_BODY, item: null },
    ];
    const { client } = clientAnswering(() =>
      apiResponse({ body: bodies.shift() }),
    );
    const api = createTaskApi(client);
    const ask = { workspaceId: 'w-1', taskId: 'run-1.a-1' };

    const item = await api.viewTask(ask);
    const malformed = await api.viewTask(ask);
    const none = await api.viewTask(ask);

    expect(item).toMatchObject({
      ok: true,
      value: { nodeKind: 'for-each', item: { index: 1, value: 'B' } },
    });
    expect(malformed.ok && malformed.value.item).toBeUndefined();
    expect(none.ok && none.value.item).toBeUndefined();
  });
});

describe('createTaskApi: caixa, posse e responsável', () => {
  it('lê a caixa de quem está logado pelo estado e pelo cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [TASK_BODY], nextCursor: null } }),
    );

    const result = await createTaskApi(client).listMyTasks({
      workspaceId: 'w-1',
      state: 'open',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/me/tasks?state=open&cursor=xyz',
    });
    expect(result).toMatchObject({ ok: true, value: { nextCursor: null } });
  });

  it('lê a caixa inteira sem filtro na consulta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await createTaskApi(client).listMyTasks({ workspaceId: 'w-1' });

    expect(lastSent().url).toBe('/panel-api/v1/workspaces/w-1/me/tasks');
  });

  it('lê os candidatos, se quem pede responde, quem assumiu, o prazo e o estado vencido da tarefa', async () => {
    const candidates = [
      { kind: 'group', id: 'g-1' },
      { kind: 'person', id: 'p-1' },
    ];
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...TASK_BODY,
          state: 'expired',
          candidates,
          eligible: false,
          claim: { personId: 'p-1', claimedAt: '2026-12-10T10:00:00Z' },
          dueAt: '2026-12-12T09:30:00Z',
        },
      }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: {
        state: 'expired',
        candidates,
        eligible: false,
        claim: { personId: 'p-1', claimedAt: '2026-12-10T10:00:00Z' },
        dueAt: '2026-12-12T09:30:00Z',
      },
    });
  });

  it('lê como livre e sem prazo a tarefa sem esses campos ou com eles fora do formato', async () => {
    const bodies = [
      TASK_BODY,
      { ...TASK_BODY, claim: { claimedAt: 'x' }, dueAt: '' },
      { ...TASK_BODY, claim: { personId: 'p-1' } },
    ];
    const { client } = clientAnswering(() =>
      apiResponse({ body: { items: bodies, nextCursor: null } }),
    );

    const result = await createTaskApi(client).listTasks({
      workspaceId: 'w-1',
    });

    if (!result.ok) {
      throw new Error('a página não foi lida');
    }
    const [plain, personless, undated] = result.value.items;
    expect(plain).toMatchObject({ claim: null, dueAt: null });
    expect(personless).toMatchObject({ claim: null, dueAt: null });
    expect(undated?.claim).toEqual({ personId: 'p-1', claimedAt: '' });
  });

  it.each([
    ['sem candidatos', { candidates: undefined }],
    ['com um candidato fora do contrato', { candidates: [{ kind: 'team' }] }],
    ['sem dizer se quem pede responde por ela', { eligible: undefined }],
    ['sem a revisão lida', { revision: undefined }],
  ])('recusa como inesperada a tarefa %s', async (_name, missing) => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...TASK_BODY, ...missing } }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('assume e devolve com a chave da intenção e lê a tarefa da resposta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: TASK_BODY }),
    );
    const api = createTaskApi(client);
    const command = {
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-1',
    };

    const claimed = await api.claimTask(command);
    const claim = lastSent();
    const released = await api.releaseTask({
      ...command,
      idempotencyKey: 'key-2',
      revision: 7,
    });
    const release = lastSent();

    expect(claim).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/claims',
    });
    expect(claim.headers['idempotency-key']).toBe('key-1');
    expect(release).toMatchObject({
      method: 'DELETE',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/claims/current',
    });
    expect(release.headers['idempotency-key']).toBe('key-2');
    expect(release.headers['if-match']).toBe('"7"');
    expect(claim.headers['if-match']).toBeUndefined();
    expect(claimed).toMatchObject({ ok: true, value: { taskId: 'run-1.a-1' } });
    expect(released.ok).toBe(true);
  });

  it('reatribui com a lista inteira de candidatos, sem id em qualquer membro', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: TASK_BODY }),
    );
    const api = createTaskApi(client);
    const base = {
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-1',
      revision: 7,
    };

    await api.assignTask({
      ...base,
      candidates: [
        { kind: 'person', id: 'p-2' },
        { kind: 'unit', id: 'u-1' },
      ],
    });
    const several = lastSent();
    await api.assignTask({ ...base, candidates: [ANY_MEMBER] });
    const anyone = lastSent();

    expect(several).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/assignments',
    });
    expect(several.headers['idempotency-key']).toBe('key-1');
    expect(several.headers['if-match']).toBe('"7"');
    expect(several.body).toEqual({
      candidates: [
        { kind: 'person', id: 'p-2' },
        { kind: 'unit', id: 'u-1' },
      ],
    });
    expect(anyone.body).toEqual({ candidates: [{ kind: 'anyone' }] });
  });
});

describe('createTaskApi: atributos de instância', () => {
  it('lê a prioridade, o estado do ciclo de vida e o dono efetivo', async () => {
    const attributes = {
      priority: 0,
      activityState: 'completed',
      actualOwner: 'p-1',
    };
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...TASK_BODY, ...attributes } }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({ ok: true, value: attributes });
  });

  it('recusa como inesperada a tarefa com o estado do ciclo de vida fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...TASK_BODY, activityState: 'perdida' } }),
    );

    const result = await createTaskApi(client).viewTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('altera a prioridade com PUT e a chave da intenção e lê a tarefa da resposta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { ...TASK_BODY, priority: 0 } }),
    );

    const result = await createTaskApi(client).prioritizeTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-1',
      priority: 0,
      revision: 7,
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'PUT',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/priority',
      body: { priority: 0 },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(sent.headers['if-match']).toBe('"7"');
    expect(result).toMatchObject({ ok: true, value: { priority: 0 } });
  });
});

describe('createTaskApi: histórico', () => {
  const ENTRY = {
    eventId: 'e-1',
    type: 'task.opened.v1',
    occurredAt: '2026-12-10T09:30:00Z',
    actor: 'system',
    correlationId: 'c-1',
    causationId: null,
    body: { step: 'step-1' },
  };

  it('lê uma página do histórico da tarefa, com o cursor e o taskId inteiro no caminho', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [ENTRY], nextCursor: '20' } }),
    );

    const result = await createTaskApi(client).listActivity({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      cursor: '10',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/activity?cursor=10',
    });
    expect(result).toEqual({
      ok: true,
      value: { items: [ENTRY], nextCursor: '20' },
    });
  });

  it('lê a primeira página sem cursor na consulta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await createTaskApi(client).listActivity({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/activity',
    );
  });

  it('recusa como inesperada a página com um registro fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { items: [{ type: 'x' }], nextCursor: null } }),
    );

    const result = await createTaskApi(client).listActivity({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});

describe('taskErrorMessage', () => {
  it('traz o motivo que o serviço deu para a decisão que a etapa não aceita', () => {
    const error = failed({
      kind: 'invalid',
      status: 400,
      problem: {
        type: 'invalid_input',
        title: 'Preencha o campo Valor.',
        status: 400,
      },
    }).error;

    expect(taskErrorMessage(error)).toBe(
      'A etapa não aceitou a decisão. Confira e tente de novo. Preencha o campo Valor.',
    );
  });

  it('usa o texto da tela para o código conhecido e a mensagem padrão para o resto', () => {
    const closed = failed({
      kind: 'unexpected',
      status: 409,
      problem: { type: 'task_closed', title: 'x', status: 409 },
    }).error;
    const unknown = failed({ kind: 'server', status: 500 }).error;
    const expired = failed({ kind: 'unexpected', status: 401 }).error;

    expect(taskErrorMessage(closed)).toBe(
      'Esta tarefa já foi decidida ou fechada. Atualize a lista para ver as abertas.',
    );
    expect(taskErrorMessage(unknown)).toBe(unknown.message);
    expect(taskErrorMessage(expired)).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('dá o texto de tela dos códigos de quem responde, da posse, do prazo e da reatribuição', () => {
    function messageOf(code: string, status: number): string {
      return taskErrorMessage(
        failed({
          kind: 'unexpected',
          status,
          problem: { type: code, title: code, status },
        }).error,
      );
    }

    expect(messageOf('not_eligible', 403)).toBe(
      'Esta tarefa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.',
    );
    expect(messageOf('not_assignee', 403)).toBe(
      'Esta tarefa está com outra pessoa, ou é de um papel, grupo, cargo ou unidade de que você não faz parte. Atualize a lista para ver quem responde por ela.',
    );
    expect(messageOf('task_already_claimed', 409)).toBe(
      'Outra pessoa assumiu esta tarefa antes. Atualize a lista para ver quem está com ela.',
    );
    expect(messageOf('task_expired', 409)).toBe(
      'O prazo desta tarefa venceu: o processo segue pelo caminho de vencimento.',
    );
    expect(messageOf('task_superseded', 409)).toContain('superada');
    expect(messageOf('assignee_not_member', 422)).toBe(
      'Uma das pessoas escolhidas não participa mais deste espaço. Tire-a da escolha e tente de novo.',
    );
  });
});

describe('refusedPeopleOf', () => {
  it('dá o id de cada pessoa que o task recusou como candidata', () => {
    const fields = [{ name: 'p-2', message: 'Não participa.' }];
    const refused = failed({
      kind: 'invalid',
      status: 422,
      problem: { type: 'assignee_not_member', title: 'x', status: 422, fields },
    }).error;
    const unnamed = failed({
      kind: 'invalid',
      status: 422,
      problem: { type: 'assignee_not_member', title: 'x', status: 422 },
    }).error;

    expect(refusedPeopleOf(refused)).toEqual(['p-2']);
    expect(refusedPeopleOf(unnamed)).toEqual([]);
  });

  it('não aponta ninguém nos outros erros, nem na falha sem resposta', () => {
    const fields = [{ name: 'f-1', message: 'Preencha.' }];
    const invalid = failed({
      kind: 'invalid',
      status: 400,
      problem: { type: 'invalid_input', title: 'x', status: 400, fields },
    }).error;
    const offline = failed({ kind: 'network' }).error;

    expect(refusedPeopleOf(invalid)).toEqual([]);
    expect(refusedPeopleOf(offline)).toEqual([]);
  });
});

describe('createTaskApi: arquivos', () => {
  const on = { workspaceId: 'w-1', taskId: 'r.t' };

  it('envia o arquivo com a chave da intenção', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 201,
        body: {
          fileId: 'f-1',
          fieldId: 'a1',
          name: 'a.pdf',
          mediaType: 'application/pdf',
          size: 3,
        },
      }),
    );

    const result = await createTaskApi(client).uploadFile({
      ...on,
      idempotencyKey: 'k-1',
      fieldId: 'a1',
      name: 'a.pdf',
      content: 'YWJj',
    });

    expect(result).toMatchObject({ ok: true, value: { fileId: 'f-1' } });
    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/tasks/r.t/files',
      method: 'POST',
      headers: { 'idempotency-key': 'k-1' },
      body: { fieldId: 'a1', name: 'a.pdf', content: 'YWJj' },
    });
  });

  it('baixa o conteúdo pelo endereço do arquivo', async () => {
    const { client, lastSent } = clientAnswering(() => new Response('abc'));

    const result = await createTaskApi(client).downloadFile({
      ...on,
      fileId: 'f-1',
    });

    expect(result.ok).toBe(true);
    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/w-1/tasks/r.t/files/f-1/content',
    );
  });
});

describe('createTaskApi: o que orienta quem resolve', () => {
  const ON_TASK = { workspaceId: 'w-1', taskId: 'run-1.a-1' };

  it('lê do detalhe o assunto, as instruções e os dados do processo', async () => {
    const brief = {
      subject: 'Compra de Notebook',
      instructions: 'Confira o orçamento.',
      expectedResult: null,
      processData: PURCHASE_DATA,
    };
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...TASK_BODY, ...brief } }),
    );

    const result = await createTaskApi(client).viewTask(ON_TASK);

    expect(result).toMatchObject({
      ok: true,
      value: {
        subject: 'Compra de Notebook',
        instructions: 'Confira o orçamento.',
        processData: PURCHASE_DATA,
      },
    });
    expect(result.ok && result.value.expectedResult).toBeUndefined();
  });

  it('usa o nome da etapa como assunto da tarefa antiga, sem dados do processo', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: TASK_BODY }));

    const result = await createTaskApi(client).viewTask(ON_TASK);

    expect(result.ok && result.value.subject).toBe('Escolher fornecedor');
    expect(result.ok && result.value.processData).toBeUndefined();
  });
});
