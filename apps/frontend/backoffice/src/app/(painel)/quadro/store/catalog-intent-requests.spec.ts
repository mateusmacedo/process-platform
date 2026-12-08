import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { boardWithTodo, loadedStore } from './command-store-test-kit';
import { lastCall, ON_BOARD } from './fake-service-test-kit';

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
