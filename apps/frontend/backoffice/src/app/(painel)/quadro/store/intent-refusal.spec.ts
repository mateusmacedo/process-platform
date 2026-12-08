import {
  API_ERROR_MESSAGES,
  type ApiError,
  failed,
} from '@/shared/api/api-result';
import type { BoardDetails } from '@/shared/api/board-contract';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import type { ProblemField } from '@/shared/api/problem';

import type { Board } from '../model/board';
import type { BoardIntent } from './board-intents';
import { type RefusalParams, refusalOf } from './intent-refusal';

const BOARD: Board = {
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [{ id: 'k-a', title: 'Papel' }],
      cardCount: 1,
    },
    {
      id: 'doing',
      title: 'Em andamento',
      cards: [],
      cardCount: 3,
      wipLimit: 3,
    },
    { id: 'plain', title: 'Sem número', cards: [], wipLimit: 4 },
  ],
  archive: [],
  labels: [],
  nextNumber: 2,
  config: { keyPrefix: 'CP' },
};

const DETAILS: BoardDetails = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  rules: [],
  doneColumnId: null,
  labels: [],
  cardCount: 3,
  legacyBindings: null,
  revision: 2,
  cardTypes: [],
  columns: [
    {
      id: 'doing',
      name: 'Em andamento',
      wip: { limit: 2, strict: true },
      hidden: false,
      locked: false,
      cardCount: 2,
      revision: 1,
    },
  ],
};

const MOVE: BoardIntent = {
  kind: 'move-card',
  cardId: 'k-a',
  columnId: 'doing',
};

interface ErrorOfParams {
  readonly status: number;
  readonly code?: string;
  readonly fields?: readonly ProblemField[];
}

function errorOf({ status, code, fields }: ErrorOfParams): ApiError {
  const result = failed({
    kind: 'unexpected',
    status,
    problem: code
      ? { type: code, title: code, status, ...(fields ? { fields } : {}) }
      : undefined,
  });
  return result.error;
}

function setup(overrides: Partial<RefusalParams> = {}) {
  const reads = {
    readLayout: vi.fn<() => Promise<BoardDetails | null>>(async () => DETAILS),
    readKnownCard: vi.fn(async () => undefined),
    rereadColumns: vi.fn(async () => undefined),
  };
  const params: RefusalParams = {
    intent: MOVE,
    error: errorOf({ status: 409, code: 'column_wip_limit' }),
    board: BOARD,
    reads,
    ...overrides,
  };
  return { reads, params };
}

describe('refusalOf: limite da coluna', () => {
  it('relê as colunas e diz a ocupação, o limite e onde o card continua', async () => {
    const { reads, params } = setup();

    const refusal = await refusalOf(params);

    expect(reads.readLayout).toHaveBeenCalledOnce();
    expect(refusal).toEqual({
      kind: 'refused',
      message:
        'Em andamento está com 2 de 2 cartões. Seu cartão continua em A fazer.',
      fields: undefined,
    });
  });

  it('relê os cards da coluna de destino e da de origem, para a tela mostrar quem encheu a coluna', async () => {
    const { reads, params } = setup();

    await refusalOf(params);

    expect(reads.rereadColumns).toHaveBeenCalledWith(['doing', 'todo']);
  });

  it('sem conseguir reler as colunas, usa a ocupação e o limite da tela', async () => {
    const { reads, params } = setup();
    reads.readLayout.mockResolvedValueOnce(null);

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(
      'Em andamento está com 3 de 3 cartões. Seu cartão continua em A fazer.',
    );
  });

  it('sem a contagem da coluna na tela, usa o limite como ocupação', async () => {
    const { reads, params } = setup({
      intent: { kind: 'move-card', cardId: 'k-a', columnId: 'plain' },
    });
    reads.readLayout.mockResolvedValueOnce(null);

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(
      'Sem número está com 4 de 4 cartões. Seu cartão continua em A fazer.',
    );
  });

  it.each([
    ['o quadro não está na tela', { board: null }],
    [
      'o card não está na tela',
      { intent: { kind: 'move-card', cardId: 'k-9', columnId: 'doing' } },
    ],
    [
      'a coluna de destino não tem limite conhecido',
      { intent: { kind: 'move-card', cardId: 'k-a', columnId: 'todo' } },
    ],
  ] as const)(
    'usa o texto do code quando %s',
    async (_caso, overrides: Partial<RefusalParams>) => {
      const { reads, params } = setup(overrides);
      reads.readLayout.mockResolvedValueOnce(null);

      const refusal = await refusalOf(params);

      expect(refusal.message).toBe(BOARD_ERROR_MESSAGES.column_wip_limit);
    },
  );

  it('só diz a ocupação quando é o movimento de um card que bate no limite', async () => {
    const { reads, params } = setup({
      intent: { kind: 'add-card', columnId: 'doing', title: 'Novo' },
    });

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(BOARD_ERROR_MESSAGES.column_wip_limit);
    expect(reads.readLayout).not.toHaveBeenCalled();
  });

  it('na criação, diz que o quadro não mudou, sem falar de um card que continua onde estava', async () => {
    const { params } = setup({
      intent: { kind: 'add-card', columnId: 'doing', title: 'Novo' },
    });

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(
      'A coluna de destino está no limite de cartões: nada mudou no quadro.',
    );
  });
});

describe('refusalOf: 412', () => {
  it('relê o card da intenção', async () => {
    const { reads, params } = setup({
      intent: { kind: 'edit-card', cardId: 'k-a', title: 'Novo' },
      error: errorOf({ status: 412, code: 'precondition_failed' }),
    });

    const refusal = await refusalOf(params);

    expect(reads.readKnownCard).toHaveBeenCalledWith('k-a');
    expect(reads.readLayout).not.toHaveBeenCalled();
    expect(refusal.message).toBe(BOARD_ERROR_MESSAGES.precondition_failed);
  });

  it('relê as colunas e os catálogos quando a intenção é do quadro', async () => {
    const { reads, params } = setup({
      intent: { kind: 'edit-label', labelId: 'l-1', name: 'Novo' },
      error: errorOf({ status: 412, code: 'precondition_failed' }),
    });

    await refusalOf(params);

    expect(reads.readLayout).toHaveBeenCalledOnce();
    expect(reads.readKnownCard).not.toHaveBeenCalled();
  });

  it('não relê nada nas outras recusas', async () => {
    const { reads, params } = setup({
      intent: { kind: 'edit-card', cardId: 'k-a', title: 'Novo' },
      error: errorOf({ status: 404, code: 'not_found' }),
    });

    await refusalOf(params);

    expect(reads.readKnownCard).not.toHaveBeenCalled();
    expect(reads.readLayout).not.toHaveBeenCalled();
  });
});

describe('refusalOf: texto e campos', () => {
  it('leva os campos recusados do serviço', async () => {
    const fields = [{ name: 'valor', message: 'campo obrigatório' }];
    const { params } = setup({
      intent: { kind: 'set-card-type', cardId: 'k-a', typeId: 't-order' },
      error: errorOf({ status: 422, code: 'invalid_card_fields', fields }),
    });

    const refusal = await refusalOf(params);

    expect(refusal).toEqual({
      kind: 'refused',
      message: `${BOARD_ERROR_MESSAGES.invalid_card_fields} valor: campo obrigatório.`,
      fields,
    });
  });

  it('deixa os campos de fora quando o serviço manda a lista vazia', async () => {
    const { params } = setup({
      intent: { kind: 'add-column', name: 'X' },
      error: errorOf({ status: 400, code: 'invalid_input', fields: [] }),
    });

    const refusal = await refusalOf(params);

    expect(refusal.fields).toBeUndefined();
  });

  it('sem um code conhecido, usa a mensagem padrão do tipo de falha', async () => {
    const { params } = setup({
      intent: { kind: 'add-column', name: 'X' },
      error: errorOf({ status: 418 }),
    });

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(API_ERROR_MESSAGES.unexpected);
  });

  it('no 401, diz que a sessão expirou', async () => {
    const { params } = setup({
      intent: { kind: 'add-column', name: 'X' },
      error: errorOf({ status: 401 }),
    });

    const refusal = await refusalOf(params);

    expect(refusal.message).toBe(BOARD_ERROR_MESSAGES.unauthenticated);
  });
});
