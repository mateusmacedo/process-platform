import { succeeded } from '@/shared/api/api-result';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { boardProcess } from '../model/process-test-data';
import {
  boardWithTodo,
  cardOnScreen,
  loadedStore,
} from './command-store-test-kit';
import { lastCall, ON_BOARD } from './fake-service-test-kit';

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
    expect(cardOnScreen({ board, cardId: 'k-a' })?.labelIds).toEqual(['l-2']);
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
