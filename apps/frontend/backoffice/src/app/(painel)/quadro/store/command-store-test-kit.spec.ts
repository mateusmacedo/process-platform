import type { Board } from '../model/board';
import {
  cardOnScreen,
  idsIn,
  laneOf,
  loadedStore,
  methods,
  methodsSince,
  setupStore,
  titlesIn,
} from './command-store-test-kit';

describe('kit do adaptador por comandos', () => {
  it('lê a coluna, os títulos, os ids e o card do quadro na tela', async () => {
    const { store } = await loadedStore();
    const board = store.snapshot().board as Board;

    expect(laneOf(board, 'todo')?.title).toBe('A fazer');
    expect(titlesIn(board, 'doing')).toEqual(['Cadeira']);
    expect(idsIn(board, 'todo')).toEqual(['k-a', 'k-b', 'k-c']);
    expect(cardOnScreen(board, 'k-d')?.title).toBe('Cadeira');
  });

  it('não acha nada quando não há quadro, coluna ou card', async () => {
    const { store } = await loadedStore();
    const board = store.snapshot().board;

    expect(laneOf(null, 'todo')).toBeUndefined();
    expect(titlesIn(null, 'todo')).toEqual([]);
    expect(idsIn(null, 'todo')).toEqual([]);
    expect(cardOnScreen(null, 'k-a')).toBeUndefined();
    expect(cardOnScreen(board, 'k-9')).toBeUndefined();
  });

  it('lista os métodos chamados, e os chamados depois de uma posição', async () => {
    const { service, store } = setupStore();
    await store.load();
    const after = service.calls.length;

    await store.send({ kind: 'add-column', name: 'Nova' });

    expect(methods(service)[0]).toBe('viewBoard');
    expect(methodsSince(service, after)).toEqual(['addColumn']);
  });
});
