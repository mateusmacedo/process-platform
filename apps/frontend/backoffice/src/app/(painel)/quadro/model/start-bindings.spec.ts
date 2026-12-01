import type { Board, BoardCard, BoardStartBinding } from './board';
import { configureBoard } from './board-settings';
import {
  boardProcess,
  CHANGED_AT,
  cardOf,
  processBoard,
  runningCard,
} from './process-test-data';
import { settleBoard } from './reactions';
import {
  activeBindings,
  BINDING_AUTHOR,
  bindingFor,
  bindingText,
  nextBindingId,
  setStartBindings,
  startBoundProcesses,
} from './start-bindings';
import { toConfig } from './stored-items';

const process = boardProcess();
const purchase = { ...process, definitionId: 'process-2', name: 'Compra' };
const any: BoardStartBinding = { id: 'start-1', laneId: 'doing', process };
const orders: BoardStartBinding = {
  id: 'start-2',
  laneId: 'doing',
  typeKey: 'order',
  process: purchase,
};

function boardWith(
  bindings: readonly BoardStartBinding[],
  todo: readonly BoardCard[] = [
    { id: 'a', title: 'A' },
    { id: 'b', title: 'B', typeId: 'order' },
  ],
): Board {
  const board = processBoard({ todo });
  return {
    ...board,
    config: {
      ...board.config,
      cardTypes: [{ id: 'order', name: 'Pedido', color: 'primary' }],
      startBindings: bindings,
    },
  };
}

interface MoveParams {
  readonly board: Board;
  readonly cardId: string;
  readonly laneId: string;
}

/** O quadro com o card no fim da coluna pedida, como a pessoa o deixaria ao arrastar. */
function moved({ board, cardId, laneId }: MoveParams): Board {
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

describe('início automático de processo', () => {
  it('inicia o processo do card que a pessoa põe na coluna, com o quadro como autor', () => {
    const before = boardWith([any]);

    const after = settle(
      before,
      moved({ board: before, cardId: 'a', laneId: 'doing' }),
    );

    const run = cardOf({ board: after, cardId: 'a' }).process;
    expect(run).toMatchObject({ definitionId: 'process-1', status: 'running' });
    expect(run?.log[0]).toMatchObject({ kind: 'started', by: BINDING_AUTHOR });
    expect(after.processes).toHaveLength(1);
    expect(cardOf({ board: after, cardId: 'b' }).process).toBeUndefined();
  });

  it('não inicia para quem já estava na coluna, para quem tem processo em andamento nem para o card criado por um processo', () => {
    const running = runningCard({ id: 'r' });
    const delegated: BoardCard = {
      id: 'd',
      title: 'D',
      stepOf: { cardId: 'r', tokenId: 't1' },
    };
    const before = boardWith([any], [running, delegated]);
    const withBoth = moved({
      board: moved({ board: before, cardId: 'r', laneId: 'doing' }),
      cardId: 'd',
      laneId: 'doing',
    });

    const after = startBoundProcesses({
      before,
      after: withBoth,
      at: CHANGED_AT,
    });

    expect(after).toBe(withBoth);
    expect(startBoundProcesses({ before: after, after, at: CHANGED_AT })).toBe(
      after,
    );
  });

  it('usa o vínculo do tipo do card antes do de qualquer tipo', () => {
    const board = boardWith([any, orders]);
    const typed = cardOf({ board, cardId: 'b' });
    const plain = cardOf({ board, cardId: 'a' });
    const defaults = { ...any, id: 'start-3', typeKey: '' };

    expect(bindingFor({ board, card: typed, laneId: 'doing' })?.id).toBe(
      'start-2',
    );
    expect(bindingFor({ board, card: plain, laneId: 'doing' })?.id).toBe(
      'start-1',
    );
    expect(bindingFor({ board, card: plain, laneId: 'todo' })).toBeUndefined();
    expect(
      bindingFor({
        board: boardWith([any, defaults]),
        card: plain,
        laneId: 'doing',
      })?.id,
    ).toBe('start-3');
    expect(
      bindingFor({ board, card: { typeId: 'gone' }, laneId: 'doing' })?.id,
    ).toBe('start-1');
  });

  it('deixa parado o vínculo da coluna de conclusão, da coluna excluída e do tipo excluído', () => {
    const board = boardWith([
      { ...any, laneId: 'done' },
      { ...any, id: 'start-2', laneId: 'gone' },
      { ...any, id: 'start-3', typeKey: 'gone' },
    ]);

    expect(activeBindings(board)).toEqual([]);
    expect(
      settle(board, moved({ board, cardId: 'a', laneId: 'done' })).lanes[2]
        ?.cards[0]?.process,
    ).toBeUndefined();
  });

  it('grava só os vínculos que valem, um por coluna e tipo', () => {
    const board = boardWith([]);
    const next = setStartBindings({
      board,
      bindings: [
        any,
        { ...orders, typeKey: undefined },
        { ...any, id: 'start-3', laneId: 'done' },
      ],
    });

    expect(next.config.startBindings).toEqual([any]);
    expect(setStartBindings({ board: next, bindings: [any] })).toBe(next);
    expect(
      setStartBindings({ board: next, bindings: [] }).config.startBindings,
    ).toBeUndefined();
    expect(
      configureBoard({ board, startBindings: [any, orders] }).config
        .startBindings,
    ).toEqual([any, orders]);
  });

  it('descreve o vínculo em uma frase e numera o próximo', () => {
    const board = boardWith([any, orders]);

    expect(bindingText({ board, binding: any })).toBe(
      'Qualquer card que entra em Em andamento inicia Processo (versão 1)',
    );
    expect(bindingText({ board, binding: orders })).toBe(
      'Card do tipo Pedido que entra em Em andamento inicia Compra (versão 1)',
    );
    expect(
      bindingText({ board, binding: { ...any, typeKey: '', laneId: 'x' } }),
    ).toBe(
      'Card do tipo Cartão que entra em coluna excluída inicia Processo (versão 1)',
    );
    expect(
      bindingText({ board, binding: { ...any, typeKey: 'gone' } }),
    ).toContain('Card do tipo excluído');
    expect(nextBindingId([any, orders])).toBe('start-3');
  });

  it('lê o vínculo gravado e descarta o que vier fora do formato', () => {
    const stored = JSON.parse(JSON.stringify(process));
    const config = toConfig({
      keyPrefix: 'QD',
      startBindings: [
        { id: 's1', laneId: 'doing', typeKey: '', process: stored },
        { id: 's2', laneId: 'doing', typeKey: 7, process: stored },
        { id: 's3', laneId: 'doing' },
        { laneId: 'doing', process: stored },
      ],
    });

    expect(
      config.startBindings?.map((item) => [item.id, item.typeKey]),
    ).toEqual([
      ['s1', ''],
      ['s2', undefined],
    ]);
    expect(config.startBindings?.[0]?.process.definitionId).toBe('process-1');
    expect(
      toConfig({ keyPrefix: 'QD', startBindings: [] }).startBindings,
    ).toBeUndefined();
  });
});
