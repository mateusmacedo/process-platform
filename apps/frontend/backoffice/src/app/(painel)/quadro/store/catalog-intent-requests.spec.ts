import { succeeded } from '@/shared/api/api-result';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { boardProcess } from '../model/process-test-data';
import {
  boardWithTodo,
  cardOnScreen,
  loadedStore,
  WORKSPACE_ID,
} from './command-store-test-kit';

const ON_BOARD = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

function lastCall(service: { calls: readonly { revision?: number }[] }) {
  return service.calls.at(-1);
}

describe('sendCatalogIntent: tipos de card', () => {
  it('cria o tipo com os campos e mostra o tipo com os campos lidos do esquema', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'add-card-type',
      name: 'Patrimônio',
      color: 'warning',
      fields: [
        { name: 'tombo', title: 'Tombo', type: 'string', required: true },
        {
          name: 'estado',
          title: 'Estado',
          type: 'string',
          options: ['novo', 'usado'],
          defaultValue: 'novo',
          required: false,
        },
      ],
    });

    const typeId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const added = store
      .snapshot()
      .board?.config.cardTypes?.find((type) => type.id === typeId);
    expect(added).toMatchObject({
      name: 'Patrimônio',
      color: 'warning',
      cardCount: 0,
      fields: [
        { name: 'tombo', title: 'Tombo', type: 'string', required: true },
        {
          name: 'estado',
          type: 'string',
          options: ['novo', 'usado'],
          defaultValue: 'novo',
          required: false,
        },
      ],
    });
  });

  it('cria o tipo sem campos', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'add-card-type',
      name: 'Simples',
      color: 'success',
    });

    const typeId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const added = store
      .snapshot()
      .board?.config.cardTypes?.find((type) => type.id === typeId);
    expect(added).toMatchObject({ name: 'Simples', fields: [] });
  });

  it('muda o nome e a cor do tipo com a revisão lida, e a seguinte leva a revisão nova', async () => {
    const { service, store } = await loadedStore();

    await store.send({
      kind: 'edit-card-type',
      typeId: 't-task',
      name: 'Atividade',
    });
    const first = lastCall(service)?.revision;
    await store.send({
      kind: 'edit-card-type',
      typeId: 't-task',
      color: 'danger',
    });

    const edited = store
      .snapshot()
      .board?.config.cardTypes?.find((type) => type.id === 't-task');
    expect(first).toBe(1);
    expect(lastCall(service)?.revision).toBe(2);
    expect(edited).toMatchObject({ name: 'Atividade', color: 'danger' });
  });

  it('no 412 do tipo, relê o catálogo e a nova tentativa passa com a revisão nova', async () => {
    const { service, store } = await loadedStore();
    await service.board.changeCardType({
      ...ON_BOARD,
      idempotencyKey: 'por-fora',
      typeId: 't-task',
      name: 'Mudou por fora',
      revision: 1,
    });

    const refused = await store.send({
      kind: 'edit-card-type',
      typeId: 't-task',
      name: 'Atividade',
    });
    const catalog = store.snapshot().board?.config.cardTypes;
    const retried = await store.send({
      kind: 'edit-card-type',
      typeId: 't-task',
      name: 'Atividade',
    });

    expect(refused).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(catalog?.find((type) => type.id === 't-task')?.name).toBe(
      'Mudou por fora',
    );
    expect(retried.kind).toBe('done');
  });

  it('troca os campos do tipo', async () => {
    const { service, store } = await loadedStore();

    await store.send({
      kind: 'card-type-fields',
      typeId: 't-order',
      fields: [
        {
          name: 'prazo',
          title: 'Prazo',
          type: 'string',
          date: true,
          required: false,
        },
      ],
    });

    const type = store
      .snapshot()
      .board?.config.cardTypes?.find((item) => item.id === 't-order');
    expect(type?.fields).toEqual([
      expect.objectContaining({ name: 'prazo', date: true, required: false }),
    ]);
    expect(lastCall(service)).toMatchObject({ method: 'defineCardTypeFields' });
  });

  it('remove o tipo que nenhum card usa, com a revisão dele', async () => {
    const { service, store } = await loadedStore();

    const outcome = await store.send({
      kind: 'remove-card-type',
      typeId: 't-task',
    });

    expect(outcome.kind).toBe('done');
    expect(
      store.snapshot().board?.config.cardTypes?.map((type) => type.id),
    ).toEqual(['t-order']);
    expect(lastCall(service)).toMatchObject({
      method: 'removeCardType',
      revision: 1,
    });
  });

  it('recusa remover o tipo em uso e o mantém no catálogo', async () => {
    const { store } = await loadedStore(
      boardWithTodo([{ id: 'k-a', title: 'Papel', typeId: 't-task' }]),
    );

    const outcome = await store.send({
      kind: 'remove-card-type',
      typeId: 't-task',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.card_type_in_use,
    });
    expect(
      store.snapshot().board?.config.cardTypes?.map((type) => type.id),
    ).toEqual(['t-order', 't-task']);
  });
});

describe('sendCatalogIntent: etiquetas', () => {
  it('cria a etiqueta e a mostra no catálogo do quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'add-label',
      name: 'Reciclado',
      color: 'success',
    });

    const labelId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(store.snapshot().board?.labels.at(-1)).toEqual({
      id: labelId,
      name: 'Reciclado',
      color: 'success',
    });
  });

  it('muda a etiqueta com a revisão do quadro, e a seguinte leva a revisão nova', async () => {
    const { service, store } = await loadedStore();

    await store.send({
      kind: 'add-label',
      name: 'Reciclado',
      color: 'success',
    });
    await store.send({ kind: 'edit-label', labelId: 'l-1', name: 'Crítico' });
    const first = lastCall(service)?.revision;
    await store.send({ kind: 'edit-label', labelId: 'l-1', color: 'warning' });

    expect(first).toBe(2);
    expect(lastCall(service)?.revision).toBe(3);
    expect(
      store.snapshot().board?.labels.find((label) => label.id === 'l-1'),
    ).toEqual({ id: 'l-1', name: 'Crítico', color: 'warning' });
  });

  it('no 412 da etiqueta, relê o catálogo e a nova tentativa passa', async () => {
    const { service, store } = await loadedStore();
    await service.board.addLabel({
      ...ON_BOARD,
      idempotencyKey: 'por-fora',
      name: 'De fora',
      color: 'info',
    });

    const refused = await store.send({
      kind: 'edit-label',
      labelId: 'l-1',
      name: 'Crítico',
    });
    const retried = await store.send({
      kind: 'edit-label',
      labelId: 'l-1',
      name: 'Crítico',
    });

    expect(refused).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.precondition_failed,
    });
    expect(store.snapshot().board?.labels.map((label) => label.name)).toEqual([
      'Crítico',
      'Fornecedor',
      'De fora',
    ]);
    expect(retried.kind).toBe('done');
  });

  it('remove a etiqueta do catálogo e dos cards na tela, e guarda a revisão nova do quadro', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([{ id: 'k-a', title: 'Papel', labelIds: ['l-1', 'l-2'] }]),
    );

    await store.send({ kind: 'remove-label', labelId: 'l-1' });
    const removal = lastCall(service)?.revision;
    await store.send({ kind: 'edit-label', labelId: 'l-2', name: 'Parceiro' });

    const board = store.snapshot().board;
    expect(board?.labels.map((label) => label.id)).toEqual(['l-2']);
    expect(cardOnScreen(board, 'k-a')?.labelIds).toEqual(['l-2']);
    expect(removal).toBe(1);
    expect(lastCall(service)?.revision).toBe(2);
  });

  it('remove a etiqueta mesmo quando o serviço não devolve a revisão nova', async () => {
    const { service, store } = await loadedStore();
    vi.spyOn(service.board, 'removeLabel').mockResolvedValueOnce(
      succeeded(null),
    );

    const outcome = await store.send({ kind: 'remove-label', labelId: 'l-1' });

    expect(outcome.kind).toBe('done');
    expect(store.snapshot().board?.labels.map((label) => label.id)).toEqual([
      'l-2',
    ]);
  });

  it('recusa remover a etiqueta que não existe e mantém o catálogo', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({ kind: 'remove-label', labelId: 'l-9' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
    expect(store.snapshot().board?.labels).toHaveLength(2);
  });

  it('recusa mudar a etiqueta que não existe', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'edit-label',
      labelId: 'l-9',
      name: 'Nada',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});

describe('sendCatalogIntent: vínculos de processo', () => {
  it('grava os inícios automáticos e os roteiros no campo de transição do quadro', async () => {
    const { store } = await loadedStore();
    const process = boardProcess();

    const outcome = await store.send({
      kind: 'legacy-bindings',
      startBindings: [{ id: 'sb-1', laneId: 'todo', process }],
      processes: [process],
    });

    const config = store.snapshot().board?.config;
    expect(outcome.kind).toBe('done');
    expect(config?.startBindings).toEqual([
      expect.objectContaining({ id: 'sb-1', laneId: 'todo', process }),
    ]);
    expect(store.snapshot().board?.processes).toEqual([process]);
  });

  it('tira o campo do serviço quando os dois ficam vazios', async () => {
    const { service, store } = await loadedStore();
    const storeLegacyBindings = vi.spyOn(service.board, 'storeLegacyBindings');
    const process = boardProcess();
    await store.send({
      kind: 'legacy-bindings',
      startBindings: [],
      processes: [process],
    });

    await store.send({
      kind: 'legacy-bindings',
      startBindings: [],
      processes: [],
    });

    expect(storeLegacyBindings.mock.calls[1][0].value).toBeNull();
    expect(store.snapshot().board?.processes).toBeUndefined();
    expect(store.snapshot().board?.config.startBindings).toBeUndefined();
  });
});
