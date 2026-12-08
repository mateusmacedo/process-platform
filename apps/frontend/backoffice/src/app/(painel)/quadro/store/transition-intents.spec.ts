import type { Board, BoardCard } from '../model/board';
import {
  boardProcess,
  processBoard,
  runningCard,
} from '../model/process-test-data';
import {
  settleTransition,
  transitionIntents,
  transitionRefusal,
} from './transition-intents';

const AT = '2026-12-06T10:00:00.000Z';

interface WithCardsParams {
  readonly board: Board;
  readonly todo: readonly BoardCard[];
}

function withCards({ board, todo }: WithCardsParams): Board {
  return {
    ...board,
    lanes: board.lanes.map((lane) =>
      lane.id === 'todo' ? { ...lane, cards: todo } : lane,
    ),
  };
}

describe('transitionIntents', () => {
  it('não pede nada quando o motor não mudou o quadro', () => {
    const board = processBoard({ todo: [runningCard({ id: 'a' })] });

    expect(transitionIntents({ before: board, after: board })).toEqual([]);
  });

  it('pede os roteiros primeiro, depois a execução, a ligação com a etapa e o movimento do card', () => {
    const plain: BoardCard = { id: 'a', title: 'Card a' };
    const before = processBoard({ todo: [plain] });
    const running = runningCard({ id: 'a' });
    const linked: BoardCard = {
      ...running,
      stepOf: { cardId: 'owner', tokenId: 'token-1' },
    };
    const after = processBoard({
      doing: [linked],
      processes: [boardProcess()],
    });

    expect(transitionIntents({ before, after })).toEqual([
      {
        kind: 'legacy-bindings',
        startBindings: [],
        processes: [boardProcess()],
      },
      { kind: 'card-process', cardId: 'a', process: running.process },
      {
        kind: 'card-step-of',
        cardId: 'a',
        stepOf: { cardId: 'owner', tokenId: 'token-1' },
      },
      {
        kind: 'move-card',
        cardId: 'a',
        columnId: 'doing',
        beforeCardId: undefined,
      },
    ]);
  });

  it('tira a execução e a ligação com `null`', () => {
    const running: BoardCard = {
      ...runningCard({ id: 'a' }),
      stepOf: { cardId: 'owner', tokenId: 'token-1' },
    };
    const before = processBoard({ todo: [running] });
    const after = withCards({
      board: before,
      todo: [{ id: 'a', title: 'Card a' }],
    });

    expect(transitionIntents({ before, after })).toEqual([
      { kind: 'card-process', cardId: 'a', process: null },
      { kind: 'card-step-of', cardId: 'a', stepOf: null },
    ]);
  });

  it('leva a execução e a ligação do card que acabou de ser criado no serviço, e ignora o card novo que não foi', () => {
    const before = processBoard();
    const child: BoardCard = {
      ...runningCard({ id: 'created' }),
      stepOf: { cardId: 'owner', tokenId: 'token-1' },
    };
    const after = withCards({
      board: before,
      todo: [child, { id: 'local', title: 'Local' }],
    });

    expect(
      transitionIntents({ before, after, createdIds: new Set(['created']) }),
    ).toEqual([
      { kind: 'card-process', cardId: 'created', process: child.process },
      {
        kind: 'card-step-of',
        cardId: 'created',
        stepOf: { cardId: 'owner', tokenId: 'token-1' },
      },
    ]);
  });

  it('não pede os roteiros quando a lista foi refeita com os mesmos itens', () => {
    const before = processBoard({ processes: [boardProcess()] });
    const after = { ...before, processes: [boardProcess()] };

    expect(transitionIntents({ before, after })).toEqual([]);
  });
});

describe('transitionRefusal', () => {
  it('recusa levar à conclusão o card com processo em andamento, com a regra ligada', () => {
    const before = processBoard({
      todo: [runningCard({ id: 'a' })],
      rules: { doneWaitsProcess: true },
    });
    const after = processBoard({
      done: [runningCard({ id: 'a' })],
      rules: { doneWaitsProcess: true },
    });

    expect(transitionRefusal({ before, after })).toMatch(/em andamento/);
  });

  it('deixa ao serviço as barreiras que são dele, como o bloqueador pendente', () => {
    const blocked: BoardCard = { id: 'a', title: 'A', blockedBy: ['b'] };
    const blocker: BoardCard = { id: 'b', title: 'B' };
    const rules = { doneWaitsBlockers: true };
    const before = processBoard({ todo: [blocked, blocker], rules });
    const after = processBoard({ todo: [blocker], done: [blocked], rules });

    expect(transitionRefusal({ before, after })).toBeUndefined();
  });
});

describe('settleTransition', () => {
  it('não leva o pai à conclusão com o último filho: essa regra é do serviço', () => {
    const rules = { parentFollowsChildren: true };
    const parent: BoardCard = { id: 'p', title: 'Pai' };
    const child: BoardCard = { id: 'c', title: 'Filho', parentId: 'p' };
    const before = processBoard({ todo: [parent, child], rules });
    const after = processBoard({ todo: [parent], done: [child], rules });

    const settled = settleTransition({ before, after, at: AT });

    expect(settled.lanes[0]?.cards.map((card) => card.id)).toEqual(['p']);
    expect(settled.config.rules).toEqual(rules);
  });
});
