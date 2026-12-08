import type { SentRequest } from './api-test-kit';
import type { BoardApi } from './board-api';

/** O resumo do quadro como o serviço o devolve. */
export const BOARD = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  rules: ['childInherits', 'outra'],
  doneColumnId: 'c-3',
  labels: [{ id: 'l-1', name: 'Urgente', color: 'danger' }],
  cardCount: 4,
  legacyBindings: null,
  revision: 7,
};

/** A coluna como o serviço a devolve. */
export const COLUMN = {
  id: 'c-2',
  name: 'Em andamento',
  wip: { limit: 3, strict: true },
  hidden: false,
  locked: false,
  cardCount: 2,
  revision: 5,
};

export const ON_BOARD = { workspaceId: 'w 1', boardId: 'b-1' };
export const ON_COLUMN = { ...ON_BOARD, columnId: 'c-2' };
export const KEY = { idempotencyKey: 'key-1' };
export const BASE = '/panel-api/v1/workspaces/w%201/boards/b-1';

/** Um comando do quadro ou das colunas, a resposta do serviço e o pedido que ele deve gerar. */
export interface CommandCase {
  readonly name: string;
  readonly send: (api: BoardApi) => Promise<unknown>;
  readonly answer: unknown;
  readonly expected: Partial<SentRequest>;
}

export const COMMANDS: readonly CommandCase[] = [
  {
    name: 'cria o quadro',
    send: (api) =>
      api.createBoard({ workspaceId: 'w 1', name: 'Compras', ...KEY }),
    answer: BOARD,
    expected: {
      url: '/panel-api/v1/workspaces/w%201/boards',
      method: 'POST',
      body: { name: 'Compras' },
    },
  },
  {
    name: 'muda o nome do quadro com a revisão',
    send: (api) =>
      api.changeBoard({ ...ON_BOARD, name: 'Vendas', revision: 7, ...KEY }),
    answer: BOARD,
    expected: { url: BASE, method: 'PATCH', body: { name: 'Vendas' } },
  },
  {
    name: 'escolhe a coluna de conclusão',
    send: (api) =>
      api.chooseDoneColumn({ ...ON_BOARD, columnId: 'c-3', ...KEY }),
    answer: BOARD,
    expected: {
      url: `${BASE}/done-column`,
      method: 'PUT',
      body: { columnId: 'c-3' },
    },
  },
  {
    name: 'tira a coluna de conclusão',
    send: (api) =>
      api.chooseDoneColumn({ ...ON_BOARD, columnId: null, ...KEY }),
    answer: BOARD,
    expected: { url: `${BASE}/done-column`, method: 'DELETE' },
  },
  {
    name: 'liga uma regra',
    send: (api) =>
      api.chooseRule({
        ...ON_BOARD,
        rule: 'childInherits',
        enabled: true,
        ...KEY,
      }),
    answer: BOARD,
    expected: { url: `${BASE}/rules/childInherits`, method: 'PUT' },
  },
  {
    name: 'desliga uma regra',
    send: (api) =>
      api.chooseRule({
        ...ON_BOARD,
        rule: 'doneWaitsBlockers',
        enabled: false,
        ...KEY,
      }),
    answer: BOARD,
    expected: { url: `${BASE}/rules/doneWaitsBlockers`, method: 'DELETE' },
  },
  {
    name: 'acrescenta a coluna',
    send: (api) => api.addColumn({ ...ON_BOARD, name: 'Revisão', ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns`,
      method: 'POST',
      body: { name: 'Revisão' },
    },
  },
  {
    name: 'renomeia a coluna',
    send: (api) =>
      api.renameColumn({ ...ON_COLUMN, name: 'Fazendo', revision: 5, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2`,
      method: 'PATCH',
      body: { name: 'Fazendo' },
    },
  },
  {
    name: 'leva a coluna para outra posição',
    send: (api) => api.moveColumn({ ...ON_COLUMN, index: 0, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2/moves`,
      method: 'POST',
      body: { index: 0 },
    },
  },
  {
    name: 'oculta a coluna',
    send: (api) => api.showColumn({ ...ON_COLUMN, hidden: true, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/hide`, method: 'POST' },
  },
  {
    name: 'mostra a coluna',
    send: (api) => api.showColumn({ ...ON_COLUMN, hidden: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/show`, method: 'POST' },
  },
  {
    name: 'trava a coluna',
    send: (api) => api.lockColumn({ ...ON_COLUMN, locked: true, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/lock`, method: 'POST' },
  },
  {
    name: 'destrava a coluna',
    send: (api) => api.lockColumn({ ...ON_COLUMN, locked: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/unlock`, method: 'POST' },
  },
  {
    name: 'põe o limite de cartões',
    send: (api) =>
      api.chooseWipLimit({ ...ON_COLUMN, limit: 3, strict: true, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2/wip-limit`,
      method: 'PUT',
      body: { limit: 3, strict: true },
    },
  },
  {
    name: 'tira o limite de cartões',
    send: (api) =>
      api.chooseWipLimit({ ...ON_COLUMN, limit: null, strict: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/wip-limit`, method: 'DELETE' },
  },
];
