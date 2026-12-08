import type { BoardDetails, CardTypeData } from '@/shared/api/board-contract';

import type { Board } from '../model/board';
import { boardProcess } from '../model/process-test-data';
import { schemaOfFields } from './card-type-fields';
import {
  cardTypeFromService,
  cardTypesOf,
  type LegacyBindings,
  legacyBindingsOf,
  legacyBindingsValue,
  withCardType,
  withLabel,
  withoutCardType,
  withoutLabel,
} from './service-catalog';

const ORDER_TYPE: CardTypeData = {
  id: 't-order',
  name: 'Pedido',
  color: 'info',
  fields: schemaOfFields([
    { name: 'valor', title: 'Valor', type: 'number', required: true },
  ]),
  cardCount: 4,
  revision: 2,
};

const TASK_TYPE: CardTypeData = {
  id: 't-task',
  name: 'Tarefa',
  color: 'primary',
  fields: {},
  cardCount: 0,
  revision: 1,
};

const DETAILS: BoardDetails = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  rules: [],
  doneColumnId: null,
  labels: [],
  cardCount: 0,
  legacyBindings: null,
  revision: 1,
  columns: [],
  cardTypes: [],
};

const BOARD: Board = {
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [
        { id: 'k-a', title: 'Papel', labelIds: ['l-1', 'l-2'] },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta', labelIds: ['l-2'] },
      ],
    },
  ],
  archive: [],
  labels: [
    { id: 'l-1', name: 'Urgente', color: 'danger' },
    { id: 'l-2', name: 'Fornecedor', color: 'info' },
  ],
  nextNumber: 4,
  config: { keyPrefix: 'CP', cardTypes: [] },
};

describe('cardTypeFromService', () => {
  it('traz o tipo com os campos lidos do esquema e a contagem de cards', () => {
    expect(cardTypeFromService(ORDER_TYPE)).toEqual({
      id: 't-order',
      name: 'Pedido',
      color: 'info',
      fields: [
        expect.objectContaining({
          name: 'valor',
          title: 'Valor',
          type: 'number',
          required: true,
        }),
      ],
      cardCount: 4,
    });
  });
});

describe('cardTypesOf', () => {
  it('lê o catálogo de tipos dos detalhes do quadro, na ordem do serviço', () => {
    const details: BoardDetails = {
      ...DETAILS,
      cardTypes: [TASK_TYPE, ORDER_TYPE],
    };

    expect(cardTypesOf(details).map((type) => type.id)).toEqual([
      't-task',
      't-order',
    ]);
  });
});

describe('withCardType', () => {
  it('troca o tipo que já está no catálogo, no lugar dele', () => {
    const board = withCardType({
      board: {
        ...BOARD,
        config: {
          ...BOARD.config,
          cardTypes: [
            cardTypeFromService(TASK_TYPE),
            cardTypeFromService(ORDER_TYPE),
          ],
        },
      },
      type: { ...TASK_TYPE, name: 'Atividade' },
    });

    expect(board.config.cardTypes?.map((type) => type.name)).toEqual([
      'Atividade',
      'Pedido',
    ]);
  });

  it('põe o tipo novo no fim do catálogo', () => {
    const board = withCardType({ board: BOARD, type: ORDER_TYPE });

    expect(board.config.cardTypes?.map((type) => type.id)).toEqual(['t-order']);
  });

  it('começa o catálogo quando o quadro ainda não tinha tipos', () => {
    const board = withCardType({
      board: { ...BOARD, config: { keyPrefix: 'CP' } },
      type: TASK_TYPE,
    });

    expect(board.config.cardTypes).toHaveLength(1);
  });
});

describe('withoutCardType', () => {
  it('tira o tipo do catálogo', () => {
    const board = withoutCardType({
      board: withCardType({
        board: withCardType({ board: BOARD, type: TASK_TYPE }),
        type: ORDER_TYPE,
      }),
      typeId: 't-task',
    });

    expect(board.config.cardTypes?.map((type) => type.id)).toEqual(['t-order']);
  });

  it('deixa o catálogo vazio quando o quadro não tinha tipos', () => {
    const board = withoutCardType({
      board: { ...BOARD, config: { keyPrefix: 'CP' } },
      typeId: 't-task',
    });

    expect(board.config.cardTypes).toEqual([]);
  });
});

describe('withLabel', () => {
  it('troca a etiqueta que já está no catálogo, no lugar dela', () => {
    const board = withLabel({
      board: BOARD,
      label: {
        id: 'l-1',
        name: 'Crítico',
        color: 'warning',
      },
    });

    expect(board.labels).toEqual([
      { id: 'l-1', name: 'Crítico', color: 'warning' },
      { id: 'l-2', name: 'Fornecedor', color: 'info' },
    ]);
  });

  it('põe a etiqueta nova no fim do catálogo', () => {
    const board = withLabel({
      board: BOARD,
      label: {
        id: 'l-3',
        name: 'Reciclado',
        color: 'success',
      },
    });

    expect(board.labels.map((label) => label.id)).toEqual([
      'l-1',
      'l-2',
      'l-3',
    ]);
  });
});

describe('withoutLabel', () => {
  it('tira a etiqueta do catálogo e dos cards que a têm, e deixa os outros como estão', () => {
    const board = withoutLabel({ board: BOARD, labelId: 'l-2' });

    expect(board.labels.map((label) => label.id)).toEqual(['l-1']);
    expect(board.lanes[0].cards.map((card) => card.labelIds)).toEqual([
      ['l-1'],
      undefined,
      [],
    ]);
    expect(board.lanes[0].cards[1]).toBe(BOARD.lanes[0].cards[1]);
  });
});

describe('legacyBindingsOf', () => {
  it('lê sem nada o campo de transição que o quadro não tem', () => {
    expect(legacyBindingsOf(null)).toEqual({});
  });

  it('lê os inícios automáticos e os roteiros do campo de transição', () => {
    const process = boardProcess();
    const stored = JSON.parse(
      JSON.stringify({
        startBindings: [
          { id: 'sb-1', laneId: 'todo', process },
          { id: 'sb-2' },
        ],
        processes: [process],
      }),
    );

    const bindings = legacyBindingsOf(stored);

    expect(bindings.startBindings).toEqual([
      expect.objectContaining({ id: 'sb-1', laneId: 'todo', process }),
    ]);
    expect(bindings.processes).toEqual([process]);
  });
});

const PARTIAL_BINDINGS: ReadonlyArray<readonly [string, LegacyBindings]> = [
  ['só os roteiros', { processes: [boardProcess()] }],
  [
    'só os inícios automáticos',
    {
      startBindings: [{ id: 'sb-1', laneId: 'todo', process: boardProcess() }],
    },
  ],
];

describe('legacyBindingsValue', () => {
  it('é nulo quando não há nada, para o serviço tirar o campo', () => {
    expect(legacyBindingsValue({})).toBeNull();
    expect(
      legacyBindingsValue({ startBindings: [], processes: [] }),
    ).toBeNull();
  });

  it.each(PARTIAL_BINDINGS)(
    'grava os dois, com a lista que falta vazia, quando há %s',
    (_caso, bindings) => {
      expect(legacyBindingsValue(bindings)).toEqual({
        startBindings: bindings.startBindings ?? [],
        processes: bindings.processes ?? [],
      });
    },
  );
});
