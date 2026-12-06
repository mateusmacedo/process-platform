import { act, renderHook } from '@testing-library/react';

import { UNKNOWN_TOKEN } from '@/shared/process/engine-result';
import { tokenAt } from '@/shared/process/engine-test-kit';

import type { BoardLane } from './model/board';
import { ALREADY_RUNNING } from './model/process-run';
import { boardProcess, cardOf, runOf } from './model/process-test-data';
import {
  type UseDocumentBoardParams,
  useDocumentBoard,
} from './use-document-board';

const initialLanes: readonly BoardLane[] = [
  { id: 'todo', title: 'A fazer', cards: [{ id: 'a', title: 'Contrato' }] },
  { id: 'done', title: 'Concluído', cards: [] },
];

const process = boardProcess();

function renderBoard(params: Partial<UseDocumentBoardParams> = {}) {
  const onRefused = vi.fn();
  const hook = renderHook(() =>
    useDocumentBoard({ initialLanes, onRefused, author: 'Ana', ...params }),
  );
  return { ...hook, onRefused };
}

describe('useDocumentBoard e o processo do card', () => {
  it('inicia o processo no card e recusa iniciar outro em andamento', async () => {
    const { result } = renderBoard();
    let refusal: string | undefined = 'não chamou';
    await act(async () => {
      refusal = await result.current.commands.startProcess({
        cardId: 'a',
        process,
      });
    });
    expect(refusal).toBeUndefined();
    const board = result.current.board;
    expect(runOf(cardOf({ board, cardId: 'a' })).status).toBe('running');
    expect(board.processes).toEqual([process]);

    await act(async () => {
      refusal = await result.current.commands.startProcess({
        cardId: 'a',
        process,
      });
    });
    expect(refusal).toBe(ALREADY_RUNNING);
    expect(result.current.board).toBe(board);
  });

  it('avança a etapa e devolve a recusa do motor', async () => {
    const { result } = renderBoard();
    act(() => {
      result.current.commands.startProcess({ cardId: 'a', process });
    });
    const run = runOf(cardOf({ board: result.current.board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    let refusal: string | undefined;
    await act(async () => {
      refusal = await result.current.commands.advanceProcess({
        cardId: 'a',
        action: { kind: 'complete', tokenId },
        by: 'Ana',
      });
    });
    expect(refusal).toBeUndefined();
    await act(async () => {
      refusal = await result.current.commands.advanceProcess({
        cardId: 'a',
        action: { kind: 'complete', tokenId },
      });
    });
    expect(refusal).toBe(UNKNOWN_TOKEN.message);
    const next = runOf(cardOf({ board: result.current.board, cardId: 'a' }));
    expect(tokenAt({ run: next, stepRef: 'b' })).toBeDefined();
  });

  it('cria o card filho da etapa e avisa quando não dá para delegar', async () => {
    const { result, onRefused } = renderBoard();
    act(() => {
      result.current.commands.startProcess({ cardId: 'a', process });
    });
    const run = runOf(cardOf({ board: result.current.board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    let childId: string | undefined;
    await act(async () => {
      childId = await result.current.commands.delegateStep({
        cardId: 'a',
        tokenId,
      });
    });
    expect(childId).toBeDefined();
    const child = cardOf({
      board: result.current.board,
      cardId: childId ?? '',
    });
    expect(child).toMatchObject({
      title: 'a',
      parentId: 'a',
      stepOf: { cardId: 'a', tokenId },
    });

    await act(async () => {
      childId = await result.current.commands.delegateStep({
        cardId: 'a',
        tokenId,
      });
    });
    expect(childId).toBeUndefined();
    expect(onRefused).toHaveBeenCalledWith('Esta etapa já está delegada.');
  });

  it('tira do card a execução cancelada', () => {
    const { result } = renderBoard();
    act(() => {
      result.current.commands.startProcess({ cardId: 'a', process });
    });
    act(() => {
      result.current.commands.advanceProcess({
        cardId: 'a',
        action: { kind: 'cancel' },
      });
    });
    act(() => {
      result.current.commands.removeProcess('a');
    });
    const board = result.current.board;
    expect(cardOf({ board, cardId: 'a' }).process).toBeUndefined();
    expect(board.processes).toBeUndefined();
  });

  it('recusa levar à coluna de conclusão o card com processo em andamento e avisa o motivo', () => {
    const { result, onRefused } = renderBoard();
    act(() => {
      result.current.commands.configure({
        doneLaneId: 'done',
        rules: { doneWaitsProcess: true },
      });
    });
    expect(result.current.board.config.rules).toEqual({
      doneWaitsProcess: true,
    });
    act(() => {
      result.current.commands.startProcess({ cardId: 'a', process });
    });
    const board = result.current.board;
    act(() => {
      result.current.commands.moveCardToLane({ cardId: 'a', laneId: 'done' });
    });
    expect(result.current.board).toBe(board);
    expect(onRefused).toHaveBeenCalledWith(
      'O card Contrato tem o processo Processo em andamento: conclua ou cancele o processo antes de levar o card para Concluído.',
    );
  });
});

describe('useDocumentBoard e as relações com outros quadros', () => {
  const relation = {
    boardId: 'board-2',
    boardName: 'Pessoas',
    cardId: 'card-3',
    key: 'PES-3',
    title: 'Admissão da Marina',
  };

  it('grava e tira a relação com o card de outro quadro', () => {
    const { result } = renderBoard();
    act(() => {
      result.current.commands.addRelation({ cardId: 'a', relation });
    });
    const card = cardOf({ board: result.current.board, cardId: 'a' });
    expect(card.relations).toEqual([relation]);
    expect(card.activity?.at(-1)?.kind).toBe('relation-added');

    act(() => {
      result.current.commands.removeRelation({ cardId: 'a', target: relation });
    });
    expect(
      cardOf({ board: result.current.board, cardId: 'a' }).relations,
    ).toBeUndefined();
  });
});
