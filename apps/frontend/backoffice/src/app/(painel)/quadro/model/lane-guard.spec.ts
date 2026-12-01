import { end, planOf, resolve, step } from '@/shared/process/engine-test-kit';

import { withGuardedLane } from './binding-guards';
import {
  type Board,
  type BoardCard,
  type BoardStartBinding,
  updateCardIn,
} from './board';
import { applyChange, changeRefusal } from './board-change';
import { startHistory } from './history';
import { guardRefusal } from './lane-guard';
import {
  boardProcess,
  CHANGED_AT,
  cardOf,
  laneCardIds,
  processBoard,
  runningCard,
  runOf,
} from './process-test-data';
import { setStartBindings } from './start-bindings';
import { toConfig } from './stored-items';

/** Roteiro com marco no Fim: start > a > end (Aprovado). */
const plan = planOf([
  step({ id: 'start', kind: 'start', to: 'a' }),
  step({ id: 'a', to: 'end' }),
  { ...end({ id: 'end' }), milestone: 'Aprovado' },
]);
const process = boardProcess(plan);
/** Vínculo de qualquer tipo que protege a coluna de conclusão e leva o card a ela no marco do Fim. */
const binding: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process,
  milestones: [{ milestone: 'Aprovado', laneId: 'done' }],
  guardedLaneIds: ['done'],
};
const REFUSAL =
  'A coluna Concluído é protegida: o card A só entra nela levado pelo processo Processo.';

interface BoardWithParams {
  readonly bindings?: readonly BoardStartBinding[];
  readonly todo?: readonly BoardCard[];
  readonly doing?: readonly BoardCard[];
  readonly done?: readonly BoardCard[];
}

function boardWith(params: BoardWithParams = {}): Board {
  const { bindings = [binding], todo = [{ id: 'a', title: 'A' }] } = params;
  const board = processBoard({
    todo,
    doing: params.doing,
    done: params.done,
    processes: [process],
  });
  return {
    ...board,
    config: {
      ...board.config,
      cardTypes: [{ id: 'order', name: 'Pedido', color: 'primary' }],
      startBindings: bindings,
    },
  };
}

interface MovedParams {
  readonly board: Board;
  readonly cardId: string;
  readonly laneId: string;
}

/** O quadro com o card no fim da coluna pedida, como a pessoa o deixaria ao arrastar. */
function moved({ board, cardId, laneId }: MovedParams): Board {
  const card = cardOf({ board, cardId });
  const lanes = board.lanes.map((lane) => {
    const cards = lane.cards.filter((item) => item.id !== cardId);
    return { ...lane, cards: lane.id === laneId ? [...cards, card] : cards };
  });
  return { ...board, lanes };
}

describe('colunas protegidas do vínculo', () => {
  it('recusa o card que a pessoa leva à coluna protegida e diz o motivo', () => {
    const board = boardWith();
    const history = startHistory(board);
    const next = moved({ board, cardId: 'a', laneId: 'done' });

    const refusal = changeRefusal({ history, next });
    const after = applyChange({ history, next, log: true, at: CHANGED_AT });

    expect(refusal).toBe(REFUSAL);
    expect(after).toBe(history);
  });

  it('recusa o card criado direto na coluna protegida', () => {
    const before = boardWith();
    const created: BoardCard = { id: 'n', title: 'Novo' };
    const lanes = before.lanes.map((lane) =>
      lane.id === 'done' ? { ...lane, cards: [created] } : lane,
    );

    const refusal = guardRefusal({ before, after: { ...before, lanes } });

    expect(refusal).toContain('o card Novo só entra nela');
  });

  it('deixa o processo levar o card à coluna protegida', () => {
    const board = boardWith({
      todo: [],
      doing: [runningCard({ id: 'r', plan })],
    });
    const run = resolve({
      plan,
      run: runOf(cardOf({ board, cardId: 'r' })),
      stepRef: 'a',
    });
    const lanes = updateCardIn({
      lanes: board.lanes,
      cardId: 'r',
      update: (card) => ({ ...card, process: run }),
    });

    const after = applyChange({
      history: startHistory(board),
      next: { ...board, lanes },
      log: true,
      at: CHANGED_AT,
    });

    expect(laneCardIds({ board: after.present, laneId: 'done' })).toEqual([
      'r',
    ]);
  });

  it('não vale para card de outro tipo nem para o card criado por um processo', () => {
    const onlyOrders = { ...binding, typeKey: 'order' };
    const delegated: BoardCard = {
      id: 'a',
      title: 'A',
      stepOf: { cardId: 'r', tokenId: 't1' },
    };
    const typed = boardWith({ bindings: [onlyOrders] });
    const order = boardWith({
      bindings: [onlyOrders],
      todo: [{ id: 'a', title: 'A', typeId: 'order' }],
    });
    const child = boardWith({ todo: [delegated] });

    const toDone = (board: Board) =>
      guardRefusal({
        before: board,
        after: moved({ board, cardId: 'a', laneId: 'done' }),
      });

    expect(toDone(typed)).toBeUndefined();
    expect(toDone(order)).toBe(REFUSAL);
    expect(toDone(child)).toBeUndefined();
  });

  it('deixa o card voltar do arquivo, sair da coluna protegida e mudar de posição nela', () => {
    const inDone = boardWith({
      todo: [],
      done: [
        { id: 'a', title: 'A' },
        { id: 'b', title: 'B' },
      ],
    });
    const [first, second] = inDone.lanes[2]?.cards ?? [];
    const archived: Board = {
      ...inDone,
      lanes: inDone.lanes.map((lane) =>
        lane.id === 'done' ? { ...lane, cards: [second as BoardCard] } : lane,
      ),
      archive: [
        {
          id: 'a',
          archivedAt: CHANGED_AT,
          cards: [{ card: first as BoardCard, laneId: 'done' }],
        },
      ],
    };
    const reordered: Board = {
      ...inDone,
      lanes: inDone.lanes.map((lane) =>
        lane.id === 'done'
          ? { ...lane, cards: [second as BoardCard, first as BoardCard] }
          : lane,
      ),
    };

    expect(guardRefusal({ before: archived, after: inDone })).toBeUndefined();
    expect(guardRefusal({ before: inDone, after: reordered })).toBeUndefined();
    expect(
      guardRefusal({
        before: inDone,
        after: moved({ board: inDone, cardId: 'a', laneId: 'todo' }),
      }),
    ).toBeUndefined();
  });
});

describe('colunas protegidas na configuração do vínculo', () => {
  it('protege e libera uma coluna do vínculo', () => {
    const bare = { ...binding, guardedLaneIds: undefined };

    const guarded = withGuardedLane({
      binding: bare,
      laneId: 'done',
      guarded: true,
    });
    const freed = withGuardedLane({
      binding: guarded,
      laneId: 'done',
      guarded: false,
    });

    expect(guarded.guardedLaneIds).toEqual(['done']);
    expect(freed.guardedLaneIds).toBeUndefined();
  });

  it('grava só as colunas que existem e não são a de entrada, na ordem do quadro', () => {
    const board = boardWith({ bindings: [] });
    const messy = {
      ...binding,
      guardedLaneIds: ['done', 'gone', 'doing', 'todo'],
    };

    const saved = setStartBindings({ board, bindings: [messy] });
    const again = setStartBindings({
      board: saved,
      bindings: saved.config.startBindings ?? [],
    });

    expect(saved.config.startBindings?.[0]?.guardedLaneIds).toEqual([
      'todo',
      'done',
    ]);
    expect(again).toBe(saved);
  });

  it('lê as colunas protegidas gravadas e descarta o que vier fora do formato', () => {
    const stored = JSON.parse(JSON.stringify(process));

    const config = toConfig({
      keyPrefix: 'QD',
      startBindings: [
        {
          id: 's1',
          laneId: 'doing',
          process: stored,
          guardedLaneIds: ['done', 7, null],
        },
        { id: 's2', laneId: 'doing', process: stored, guardedLaneIds: 'done' },
      ],
    });

    expect(config.startBindings?.[0]?.guardedLaneIds).toEqual(['done']);
    expect(config.startBindings?.[1]?.guardedLaneIds).toBeUndefined();
  });
});
