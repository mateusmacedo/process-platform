import { describe, expect, it } from 'vitest';

import {
  fakeAutomation,
  fakeAutomationApi,
  fakeDefinition,
  fakeInvalidRefusal,
  fakeRunResult,
} from './automation-api-fake';

const ON_BOARD = { workspaceId: 'w-1', boardId: 'board-1' };

describe('fakeAutomationApi', () => {
  it('lista as automações guardadas e os modelos', async () => {
    const api = fakeAutomationApi([fakeAutomation()]);

    const list = await api.listAutomations(ON_BOARD);
    const templates = await api.listTemplates({ workspaceId: 'w-1' });

    expect(list.ok && list.value).toHaveLength(1);
    expect(templates.ok && templates.value).toHaveLength(1);
  });

  it('cria com revisão 1 e guarda a definição recebida', async () => {
    const api = fakeAutomationApi([]);

    const created = await api.createAutomation({
      ...ON_BOARD,
      idempotencyKey: 'k',
      definition: fakeDefinition(),
    });

    expect(created.ok && created.value.revision).toBe(1);
    expect(api.automations()).toHaveLength(1);
    expect(api.definitions).toHaveLength(1);
  });

  it('recusa criação sem nome com 422 e o campo name', async () => {
    const api = fakeAutomationApi([]);

    const created = await api.createAutomation({
      ...ON_BOARD,
      idempotencyKey: 'k',
      definition: fakeDefinition({ name: ' ' }),
    });

    expect(!created.ok && created.error.status).toBe(422);
    expect(!created.ok && created.error.problem?.fields).toEqual([
      { name: 'name', message: 'O nome da automação é obrigatório.' },
    ]);
    expect(api.automations()).toHaveLength(0);
  });

  it('altera e sobe a revisão quando o If-Match confere', async () => {
    const api = fakeAutomationApi([fakeAutomation()]);

    const changed = await api.changeAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      revision: 1,
      definition: fakeDefinition({ enabled: false }),
    });

    expect(changed.ok && changed.value.revision).toBe(2);
    expect(changed.ok && changed.value.automation.enabled).toBe(false);
  });

  it('recusa a alteração com revisão antiga com 412 precondition_failed', async () => {
    const api = fakeAutomationApi([fakeAutomation()]);

    const changed = await api.changeAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      revision: 9,
      definition: fakeDefinition(),
    });

    expect(!changed.ok && changed.error.status).toBe(412);
    expect(!changed.ok && changed.error.problem?.type).toBe(
      'precondition_failed',
    );
  });

  it('responde não encontrada para uma automação que não existe', async () => {
    const api = fakeAutomationApi([]);

    const read = await api.getAutomation({
      ...ON_BOARD,
      automationId: 'nao-existe',
    });
    const changed = await api.changeAutomation({
      ...ON_BOARD,
      automationId: 'nao-existe',
      idempotencyKey: 'k',
      revision: 1,
      definition: fakeDefinition(),
    });
    const tested = await api.testAutomation({
      ...ON_BOARD,
      automationId: 'nao-existe',
      idempotencyKey: 'k',
      test: {
        type: 'card.moved',
        version: 1,
        card: {
          id: 'c',
          column: 'x',
          assignee: '',
          parent: '',
          due: '',
          labels: [],
          fields: {},
        },
      },
    });

    expect(!read.ok && read.error.kind).toBe('not-found');
    expect(!changed.ok && changed.error.kind).toBe('not-found');
    expect(!tested.ok && tested.error.kind).toBe('not-found');
  });

  it('remove a automação e devolve vazio', async () => {
    const api = fakeAutomationApi([fakeAutomation()]);

    const removed = await api.removeAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      revision: 1,
    });

    expect(removed.ok).toBe(true);
    expect(api.automations()).toHaveLength(0);
  });

  it('devolve o teste a seco conforme a automação estiver ligada', async () => {
    const api = fakeAutomationApi([
      fakeAutomation({ id: 'aut-2', enabled: false }),
      fakeAutomation(),
    ]);
    const test = {
      type: 'card.moved',
      version: 1,
      card: {
        id: 'c',
        column: 'x',
        assignee: '',
        parent: '',
        due: '',
        labels: [],
        fields: {},
      },
    };

    const off = await api.testAutomation({
      ...ON_BOARD,
      automationId: 'aut-2',
      idempotencyKey: 'k',
      test,
    });
    const on = await api.testAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      test,
    });

    expect(off.ok && off.value).toEqual(fakeRunResult(false));
    expect(on.ok && on.value.wouldRun).toBe(true);
  });

  it('aplica a recusa injetada no lugar da resposta da operação', async () => {
    const api = fakeAutomationApi([fakeAutomation()], {
      refuse: (operation) =>
        operation === 'listAutomations' ? fakeInvalidRefusal([]) : null,
    });

    const list = await api.listAutomations(ON_BOARD);
    const templates = await api.listTemplates({ workspaceId: 'w-1' });

    expect(!list.ok && list.error.status).toBe(422);
    expect(templates.ok).toBe(true);
  });

  it('aplica a recusa injetada também às operações de escrita e de leitura de uma automação', async () => {
    const api = fakeAutomationApi([fakeAutomation()], {
      refuse: () => ({ kind: 'server', status: 500 }),
    });

    const read = await api.getAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
    });
    const created = await api.createAutomation({
      ...ON_BOARD,
      idempotencyKey: 'k',
      definition: fakeDefinition(),
    });
    const removed = await api.removeAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      revision: 1,
    });
    const changed = await api.changeAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      revision: 1,
      definition: fakeDefinition(),
    });
    const tested = await api.testAutomation({
      ...ON_BOARD,
      automationId: 'aut-1',
      idempotencyKey: 'k',
      test: {
        type: 'card.moved',
        version: 1,
        card: {
          id: 'c',
          column: 'x',
          assignee: '',
          parent: '',
          due: '',
          labels: [],
          fields: {},
        },
      },
    });

    expect(!read.ok && read.error.kind).toBe('server');
    expect(!created.ok && created.error.kind).toBe('server');
    expect(!removed.ok && removed.error.kind).toBe('server');
    expect(!changed.ok && changed.error.kind).toBe('server');
    expect(!tested.ok && tested.error.kind).toBe('server');
  });
});
