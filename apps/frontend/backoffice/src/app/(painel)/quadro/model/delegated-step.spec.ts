import { step, tokenRefs } from '@/shared/process/engine-test-kit';
import { planAround, reviewFields } from '@/shared/process/engine-test-plans';

import type { Board, BoardCard } from './board';
import { applyChange } from './board-change';
import { moveCardToLane } from './cards';
import { delegatedStepOf, needsInput } from './delegated-step';
import { startHistory } from './history';
import {
  boardProcess,
  CHANGED_AT,
  cardOf,
  delegatedPair,
  laneCardIds,
  processBoard,
  runOf,
} from './process-test-data';
import { resolveDelegatedStep, STEP_NOT_DELEGATED } from './step-delegation';

const review = step({
  id: 'Revisar',
  to: 'done',
  data: {
    fields: reviewFields,
    events: [
      {
        id: 'falhou',
        label: 'Falhou',
        trigger: 'error',
        interrupting: true,
        to: 'other',
      },
    ],
  },
});
const reviewPlan = planAround(review);
const plainPlan = planAround(step({ id: 'Conferir', to: 'done' }));

interface PairBoardParams {
  readonly stepRef: string;
  readonly childCard?: Partial<BoardCard>;
  readonly withBlockerRule?: boolean;
}

/** Quadro com o card dono `c1` em "A fazer" e o filho `c2`, que executa a etapa, em "Em andamento". */
function pairBoard(params: PairBoardParams): Board {
  const plan = params.stepRef === 'Revisar' ? reviewPlan : plainPlan;
  const pair = delegatedPair({
    ownerId: 'c1',
    childId: 'c2',
    stepRef: params.stepRef,
    plan,
  });
  return processBoard({
    todo: [pair.owner, { id: 'b', title: 'Bloqueador' }],
    doing: [{ ...pair.child, ...params.childCard }],
    processes: [boardProcess(plan)],
    rules: params.withBlockerRule ? { doneWaitsBlockers: true } : undefined,
  });
}

function child(board: Board): BoardCard {
  return cardOf({ board, cardId: 'c2' });
}

describe('delegatedStepOf', () => {
  it('acha a etapa que o card filho executa e o card dono dela', () => {
    const board = pairBoard({ stepRef: 'Revisar' });

    const delegated = delegatedStepOf({ board, card: child(board) });

    expect(delegated?.owner.id).toBe('c1');
    expect(delegated?.active.step.id).toBe('Revisar');
  });

  it('não acha nada no card sem ligação e no que aponta um dono ou uma ficha que não existe', () => {
    const board = pairBoard({ stepRef: 'Revisar' });
    const owner = cardOf({ board, cardId: 'c1' });

    expect(delegatedStepOf({ board, card: owner })).toBeUndefined();
    expect(
      delegatedStepOf({
        board,
        card: { ...child(board), stepOf: { cardId: 'sumiu', tokenId: 't' } },
      }),
    ).toBeUndefined();
    expect(
      delegatedStepOf({
        board,
        card: { ...child(board), stepOf: { cardId: 'c1', tokenId: 'outra' } },
      }),
    ).toBeUndefined();
    expect(
      delegatedStepOf({
        board: { ...board, processes: [] },
        card: child(board),
      }),
    ).toBeUndefined();
  });
});

describe('needsInput', () => {
  it('diz que a etapa com campo obrigatório pede dados, e a simples, não', () => {
    const withFields = pairBoard({ stepRef: 'Revisar' });
    const plain = pairBoard({ stepRef: 'Conferir' });

    const reviewStep = delegatedStepOf({
      board: withFields,
      card: child(withFields),
    });
    const plainStep = delegatedStepOf({ board: plain, card: child(plain) });

    expect(reviewStep && needsInput(reviewStep.active)).toBe(true);
    expect(plainStep && needsInput(plainStep.active)).toBe(false);
  });
});

describe('resolveDelegatedStep', () => {
  function tokenId(board: Board): string {
    return child(board).stepOf?.tokenId ?? '';
  }

  it('conclui a etapa no processo do dono, com os dados, e leva o filho para a conclusão', () => {
    const board = pairBoard({ stepRef: 'Revisar' });

    const change = resolveDelegatedStep({
      board,
      cardId: 'c2',
      at: CHANGED_AT,
      by: 'Ana',
      action: {
        kind: 'complete',
        tokenId: tokenId(board),
        values: { opinion: 'Favorável', agreed: true },
      },
    });

    if (!change.ok) {
      throw new Error(change.message);
    }
    const owner = runOf(cardOf({ board: change.board, cardId: 'c1' }));
    expect(tokenRefs(owner)).toEqual(['done']);
    expect(owner.data?.Revisar?.values).toEqual({
      opinion: 'Favorável',
      agreed: true,
    });
    expect(laneCardIds({ board: change.board, laneId: 'done' })).toEqual([
      'c2',
    ]);
  });

  it('repassa a recusa do motor e não move o filho', () => {
    const board = pairBoard({ stepRef: 'Revisar' });

    const change = resolveDelegatedStep({
      board,
      cardId: 'c2',
      at: CHANGED_AT,
      action: { kind: 'complete', tokenId: tokenId(board) },
    });

    expect(change).toEqual({
      ok: false,
      message: 'Preencha os campos obrigatórios: Parecer, De acordo.',
    });
  });

  it('a exceção acionada no filho segue o desvio do processo e deixa o filho onde está', () => {
    const board = pairBoard({ stepRef: 'Revisar' });

    const change = resolveDelegatedStep({
      board,
      cardId: 'c2',
      at: CHANGED_AT,
      action: { kind: 'raise', tokenId: tokenId(board), eventId: 'falhou' },
    });

    if (!change.ok) {
      throw new Error(change.message);
    }
    expect(
      tokenRefs(runOf(cardOf({ board: change.board, cardId: 'c1' }))),
    ).toEqual(['other']);
    expect(laneCardIds({ board: change.board, laneId: 'doing' })).toEqual([
      'c2',
    ]);
  });

  it('recusa quando uma regra do quadro não deixa o filho entrar na conclusão', () => {
    const board = pairBoard({
      stepRef: 'Conferir',
      childCard: { blockedBy: ['b'] },
      withBlockerRule: true,
    });

    const change = resolveDelegatedStep({
      board,
      cardId: 'c2',
      at: CHANGED_AT,
      action: { kind: 'complete', tokenId: tokenId(board) },
    });

    expect(change.ok).toBe(false);
    expect(!change.ok && change.message).toContain(
      'está bloqueado por Bloqueador',
    );
  });

  it('recusa o card que não executa etapa e o que não está no quadro', () => {
    const board = pairBoard({ stepRef: 'Revisar' });
    const action = { kind: 'complete' as const, tokenId: tokenId(board) };
    const refused = { ok: false, message: STEP_NOT_DELEGATED };

    expect(
      resolveDelegatedStep({ board, cardId: 'c1', at: CHANGED_AT, action }),
    ).toEqual(refused);
    expect(
      resolveDelegatedStep({ board, cardId: 'sumiu', at: CHANGED_AT, action }),
    ).toEqual(refused);
  });
});

describe('card filho levado à coluna de conclusão', () => {
  function movedToDone(board: Board): Board {
    const next = {
      ...board,
      lanes: moveCardToLane({
        lanes: board.lanes,
        cardId: 'c2',
        laneId: 'done',
      }),
    };
    return applyChange({
      history: startHistory(board),
      next,
      log: true,
      at: CHANGED_AT,
    }).present;
  }

  it('é recusado enquanto a etapa que ele executa pede dados', () => {
    const board = pairBoard({ stepRef: 'Revisar' });

    const after = movedToDone(board);

    expect(after).toBe(board);
  });

  it('conclui a etapa que não pede nada', () => {
    const board = pairBoard({ stepRef: 'Conferir' });

    const after = movedToDone(board);

    expect(laneCardIds({ board: after, laneId: 'done' })).toEqual(['c2']);
    expect(tokenRefs(runOf(cardOf({ board: after, cardId: 'c1' })))).toEqual([
      'done',
    ]);
  });
});
