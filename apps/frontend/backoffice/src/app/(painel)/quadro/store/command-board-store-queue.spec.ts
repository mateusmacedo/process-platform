import type { Board } from '../model/board';
import {
  type BoardSeed,
  createFakeBoardService,
  type FakeBoardService,
} from './board-service-test-kit';
import { createCommandBoardStore } from './command-board-store';

const SEED: BoardSeed = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  columns: [
    {
      id: 'todo',
      name: 'A fazer',
      cards: [
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ],
    },
    { id: 'done', name: 'Concluído' },
  ],
};

function setup() {
  const service = createFakeBoardService();
  service.seed(SEED);
  let keys = 0;
  const store = createCommandBoardStore({
    api: service,
    workspaceId: 'w-1',
    boardId: SEED.id,
    newKey: () => {
      keys += 1;
      return `key-${keys}`;
    },
  });
  return { service, store };
}

function titlesIn(board: Board | null, laneId: string): string[] {
  const lane = board?.lanes.find((candidate) => candidate.id === laneId);
  return lane?.cards.map((card) => card.title) ?? [];
}

describe('createCommandBoardStore: edições seguidas', () => {
  function editKeys(service: FakeBoardService) {
    return service.calls
      .filter((call) => call.method === 'editCard')
      .map((call) => call.idempotencyKey);
  }

  it('junta as edições do mesmo card que esperam a vez num comando só', async () => {
    const { service, store } = setup();
    await store.load();

    const move = store.send({
      kind: 'move-card',
      cardId: 'k-b',
      columnId: 'done',
    });
    const typed = ['P', 'Pa', 'Papelaria'].map((title) =>
      store.send({ kind: 'edit-card', cardId: 'k-a', title }),
    );
    const outcomes = await Promise.all([move, ...typed]);

    expect(outcomes.map((outcome) => outcome.kind)).toEqual([
      'done',
      'done',
      'done',
      'done',
    ]);
    expect(editKeys(service)).toEqual(['key-2']);
    await store.refresh();
    expect(titlesIn(store.snapshot().board, 'todo')).toEqual([
      'Papelaria',
      'Caneta',
    ]);
  });

  it('não junta à edição já enviada, que a nova tentativa repete igual', async () => {
    const { service, store } = setup();
    await store.load();
    service.failNext('editCard', { kind: 'network' });

    const first = store.send({ kind: 'edit-card', cardId: 'k-a', title: 'A' });
    await store.flush();
    const second = store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'AB',
    });
    store.retry();
    await Promise.all([first, second]);

    expect(editKeys(service)).toEqual(['key-1', 'key-1', 'key-2']);
    await store.refresh();
    expect(titlesIn(store.snapshot().board, 'todo')[0]).toBe('AB');
  });
});
