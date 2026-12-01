import { end, planOf, resolve, step } from '@/shared/process/engine-test-kit';

import {
  type Board,
  type BoardCard,
  type BoardLane,
  type BoardRules,
  type BoardStartBinding,
  updateCardIn,
} from './board';
import { bindingMilestones, withMilestoneLane } from './milestones';
import {
  boardProcess,
  CHANGED_AT,
  cardOf,
  laneCardIds,
  processBoard,
  runningCard,
  runOf,
} from './process-test-data';
import { settleBoard } from './reactions';
import { setStartBindings } from './start-bindings';
import { toConfig } from './stored-items';

/** Roteiro com três marcos: start > a (Em execução) > b (Em revisão) > end (Aprovado). */
const plan = planOf([
  step({ id: 'start', kind: 'start', to: 'a' }),
  step({ id: 'a', to: 'b', data: { milestone: 'Em execução' } }),
  step({ id: 'b', to: 'end', data: { milestone: 'Em revisão' } }),
  { ...end({ id: 'end' }), milestone: 'Aprovado' },
]);
const process = boardProcess(plan);
const binding: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process,
  milestones: [
    { milestone: 'Em revisão', laneId: 'review' },
    { milestone: 'Aprovado', laneId: 'todo' },
  ],
};

interface BoardWithParams {
  readonly bindings?: readonly BoardStartBinding[];
  readonly todo?: readonly BoardCard[];
  readonly doing?: readonly BoardCard[];
  readonly rules?: BoardRules;
  /** O que muda na coluna "Em revisão", como bloqueio ou limite. */
  readonly review?: Partial<BoardLane>;
}

/** Quadro de quatro colunas: A fazer, Em andamento, Em revisão e Concluído, com os inícios automáticos dados. */
function boardWith(params: BoardWithParams = {}): Board {
  const { bindings = [binding], todo, doing, rules } = params;
  const board = processBoard({ todo, doing, rules, processes: [process] });
  const review: BoardLane = {
    id: 'review',
    title: 'Em revisão',
    cards: [],
    ...params.review,
  };
  return {
    ...board,
    lanes: [...board.lanes.slice(0, 2), review, ...board.lanes.slice(2)],
    config: {
      ...board.config,
      cardTypes: [{ id: 'order', name: 'Pedido', color: 'primary' }],
      startBindings: bindings,
    },
  };
}

interface ResolvedParams {
  readonly board: Board;
  readonly cardId: string;
  readonly stepRef: string;
}

/** O quadro com a etapa do card concluída, antes das reações. */
function resolved({ board, cardId, stepRef }: ResolvedParams): Board {
  const run = runOf(cardOf({ board, cardId }));
  const next = resolve({ plan, run, stepRef });
  const lanes = updateCardIn({
    lanes: board.lanes,
    cardId,
    update: (card) => ({ ...card, process: next }),
  });
  return { ...board, lanes };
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

function settle(before: Board, after: Board): Board {
  return settleBoard({ before, after, at: CHANGED_AT });
}

/** O quadro depois de concluir a etapa do card e de o quadro reagir. */
function afterStep(params: ResolvedParams): Board {
  return settle(params.board, resolved(params));
}

describe('marcos do vínculo movem o card', () => {
  it('leva o card para a coluna do marco quando a execução chega à etapa', () => {
    const before = boardWith({ doing: [runningCard({ id: 'r', plan })] });

    const after = afterStep({ board: before, cardId: 'r', stepRef: 'a' });

    expect(laneCardIds({ board: after, laneId: 'review' })).toEqual(['r']);
    expect(runOf(cardOf({ board: after, cardId: 'r' })).milestone?.name).toBe(
      'Em revisão',
    );
  });

  it('segue o marco da primeira etapa do processo que o quadro iniciou, sem iniciar de novo', () => {
    const first = withMilestoneLane({
      binding,
      milestone: 'Em execução',
      laneId: 'review',
    });
    const before = boardWith({
      bindings: [first],
      todo: [{ id: 'a', title: 'A' }],
    });

    const after = settle(
      before,
      moved({ board: before, cardId: 'a', laneId: 'doing' }),
    );

    const run = runOf(cardOf({ board: after, cardId: 'a' }));
    expect(laneCardIds({ board: after, laneId: 'review' })).toEqual(['a']);
    expect(run.log.filter((event) => event.kind === 'started')).toHaveLength(1);
  });

  it('deixa o card onde está quando o marco não tem coluna', () => {
    const before = boardWith({ todo: [{ id: 'a', title: 'A' }] });

    const after = settle(
      before,
      moved({ board: before, cardId: 'a', laneId: 'doing' }),
    );

    expect(laneCardIds({ board: after, laneId: 'doing' })).toEqual(['a']);
    expect(runOf(cardOf({ board: after, cardId: 'a' })).milestone?.name).toBe(
      'Em execução',
    );
  });

  it('leva o card pelo marco do Fim, e a regra de fim de processo prevalece quando ligada', () => {
    const atB = afterStep({
      board: boardWith({ doing: [runningCard({ id: 'r', plan })] }),
      cardId: 'r',
      stepRef: 'a',
    });
    const withRule: Board = {
      ...atB,
      config: { ...atB.config, rules: { processEndMovesCard: true } },
    };

    const free = afterStep({ board: atB, cardId: 'r', stepRef: 'b' });
    const ruled = afterStep({ board: withRule, cardId: 'r', stepRef: 'b' });

    expect(laneCardIds({ board: free, laneId: 'todo' })).toEqual(['r']);
    expect(laneCardIds({ board: ruled, laneId: 'done' })).toEqual(['r']);
  });

  it('não põe o card em coluna bloqueada', () => {
    const before = boardWith({
      doing: [runningCard({ id: 'r', plan })],
      review: { locked: true },
    });

    const after = afterStep({ board: before, cardId: 'r', stepRef: 'a' });

    expect(laneCardIds({ board: after, laneId: 'doing' })).toEqual(['r']);
  });

  it('entra na coluna cheia que bloqueia a entrada de pessoas', () => {
    const before = boardWith({
      doing: [runningCard({ id: 'r', plan })],
      review: {
        cards: [{ id: 'x', title: 'X' }],
        wipEnabled: true,
        wipLimit: 1,
        wipStrict: true,
      },
    });

    const after = afterStep({ board: before, cardId: 'r', stepRef: 'a' });

    expect(laneCardIds({ board: after, laneId: 'review' })).toEqual(['x', 'r']);
  });

  it('não move a execução de outra versão nem o card de outro tipo', () => {
    const otherVersion = { ...binding, process: { ...process, version: 2 } };
    const onlyOrders = { ...binding, typeKey: 'order' };
    const card = runningCard({ id: 'r', plan });

    const versioned = afterStep({
      board: boardWith({ bindings: [otherVersion], doing: [card] }),
      cardId: 'r',
      stepRef: 'a',
    });
    const typed = afterStep({
      board: boardWith({ bindings: [onlyOrders], doing: [card] }),
      cardId: 'r',
      stepRef: 'a',
    });
    const order = afterStep({
      board: boardWith({
        bindings: [onlyOrders],
        doing: [{ ...card, typeId: 'order' }],
      }),
      cardId: 'r',
      stepRef: 'a',
    });

    expect(laneCardIds({ board: versioned, laneId: 'doing' })).toEqual(['r']);
    expect(laneCardIds({ board: typed, laneId: 'doing' })).toEqual(['r']);
    expect(laneCardIds({ board: order, laneId: 'review' })).toEqual(['r']);
  });

  it('não repete o movimento quando a pessoa tira o card da coluna do marco', () => {
    const inReview = afterStep({
      board: boardWith({ doing: [runningCard({ id: 'r', plan })] }),
      cardId: 'r',
      stepRef: 'a',
    });

    const after = settle(
      inReview,
      moved({ board: inReview, cardId: 'r', laneId: 'doing' }),
    );

    expect(laneCardIds({ board: after, laneId: 'doing' })).toEqual(['r']);
  });
});

describe('marcos na configuração do vínculo', () => {
  it('lista os marcos da versão vinculada e liga, troca e desliga a coluna de um marco', () => {
    const bare = { ...binding, milestones: undefined };

    const linked = withMilestoneLane({
      binding: bare,
      milestone: 'Aprovado',
      laneId: 'done',
    });
    const changed = withMilestoneLane({
      binding: linked,
      milestone: 'Aprovado',
      laneId: 'todo',
    });
    const cleared = withMilestoneLane({
      binding: changed,
      milestone: 'Aprovado',
      laneId: '',
    });

    expect(bindingMilestones(binding)).toEqual([
      'Em execução',
      'Em revisão',
      'Aprovado',
    ]);
    expect(linked.milestones).toEqual([
      { milestone: 'Aprovado', laneId: 'done' },
    ]);
    expect(changed.milestones).toEqual([
      { milestone: 'Aprovado', laneId: 'todo' },
    ]);
    expect(cleared.milestones).toBeUndefined();
  });

  it('grava só os marcos da versão com coluna que existe, na ordem do roteiro', () => {
    const board = boardWith({ bindings: [] });
    const messy: BoardStartBinding = {
      ...binding,
      milestones: [
        { milestone: 'Aprovado', laneId: 'done' },
        { milestone: 'Sumiu do processo', laneId: 'todo' },
        { milestone: 'Em revisão', laneId: 'gone' },
        { milestone: 'Em execução', laneId: 'review' },
      ],
    };

    const saved = setStartBindings({ board, bindings: [messy] });

    expect(saved.config.startBindings?.[0]?.milestones).toEqual([
      { milestone: 'Em execução', laneId: 'review' },
      { milestone: 'Aprovado', laneId: 'done' },
    ]);
  });

  it('reconhece a mudança de coluna de um marco e devolve o próprio quadro quando nada muda', () => {
    const board = boardWith();
    const changed = withMilestoneLane({
      binding,
      milestone: 'Em revisão',
      laneId: 'done',
    });

    const same = setStartBindings({ board, bindings: [binding] });
    const next = setStartBindings({ board, bindings: [changed] });

    expect(same).toBe(board);
    expect(next.config.startBindings?.[0]?.milestones).toEqual([
      { milestone: 'Em revisão', laneId: 'done' },
      { milestone: 'Aprovado', laneId: 'todo' },
    ]);
  });

  it('lê os marcos gravados e descarta o que vier fora do formato', () => {
    const stored = JSON.parse(JSON.stringify(process));

    const config = toConfig({
      keyPrefix: 'QD',
      startBindings: [
        {
          id: 's1',
          laneId: 'doing',
          process: stored,
          milestones: [
            { milestone: 'Em revisão', laneId: 'review' },
            { milestone: 7, laneId: 'review' },
            { milestone: 'Aprovado' },
            'Aprovado',
          ],
        },
        { id: 's2', laneId: 'doing', process: stored, milestones: 'nenhum' },
      ],
    });

    expect(config.startBindings?.[0]?.milestones).toEqual([
      { milestone: 'Em revisão', laneId: 'review' },
    ]);
    expect(config.startBindings?.[1]?.milestones).toBeUndefined();
  });
});
