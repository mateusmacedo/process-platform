import type { LabelRecord } from './records';
import type { BoardSeed, ColumnSeed } from './seeds';
import type { WorkspaceMember, WorkspaceRole } from './world';

/** O quadro que o painel abre quando o endereço não pede outro: o primeiro da lista do workspace. */
export const MAIN_BOARD_ID = 'board-1';
export const MAIN_BOARD_NAME = 'Quadro principal';

/** A pessoa logada no e2e, que também é membro do workspace ativo. */
export const E2E_PERSON: WorkspaceMember = {
  personId: 'person-e2e',
  name: 'Usuário',
  email: 'usuario@e2e.local',
  roles: [],
};

/** Outra pessoa do workspace, para o responsável do card. */
export const OTHER_PERSON: WorkspaceMember = {
  personId: 'person-ana',
  name: 'Ana Souza',
  email: 'ana@e2e.local',
  roles: [],
};

/**
 * Um papel que o teste da atribuição dá a uma pessoa (`board.defineRole` e `board.giveRoles`): a base não tem papel, e
 * nenhuma pessoa o tem até o teste dar.
 */
export const BUYERS_ROLE: WorkspaceRole = {
  id: 'role-buyers',
  name: 'Compras',
  permissions: ['tasks:read', 'tasks:complete'],
};

export const BASELINE_LABELS: readonly LabelRecord[] = [
  { id: 'label-1', name: 'Urgente', color: 'danger' },
  { id: 'label-2', name: 'Ideia', color: 'info' },
  { id: 'label-3', name: 'Revisar', color: 'warning' },
];

const BASELINE_COLUMNS: readonly ColumnSeed[] = [
  {
    id: 'todo',
    name: 'A fazer',
    cards: [
      {
        id: 'item-1',
        title: 'Item 1',
        description: 'Card de exemplo, sem tipo definido.',
        labelIds: ['label-2'],
        checklist: [
          { id: 'check-1', text: 'Primeiro passo', done: true },
          { id: 'check-2', text: 'Segundo passo', done: false },
        ],
      },
      { id: 'item-2', title: 'Item 2', parentId: 'item-1' },
      { id: 'item-3', title: 'Item 3', parentId: 'item-1' },
    ],
  },
  {
    id: 'doing',
    name: 'Em andamento',
    cards: [{ id: 'item-4', title: 'Item 4', labelIds: ['label-1'] }],
  },
  { id: 'done', name: 'Concluído' },
];

/** A base de todo teste: o quadro principal com quatro cards, dois deles filhos do primeiro, e três etiquetas. */
export function baselineBoard(): BoardSeed {
  return {
    id: MAIN_BOARD_ID,
    name: MAIN_BOARD_NAME,
    codePrefix: 'QD',
    labels: BASELINE_LABELS,
    columns: BASELINE_COLUMNS,
  };
}

export interface LaneCards {
  readonly id: string;
  readonly name: string;
  /** Títulos dos cards, na ordem da coluna. */
  readonly cards: readonly string[];
}

export interface BoardOfParams {
  readonly lanes: readonly LaneCards[];
  /** Sem `id` e `name`, o quadro semeado é o principal. */
  readonly id?: string;
  readonly name?: string;
}

/** Um quadro só com colunas e cards de título, numerados na ordem em que aparecem (`QD-1`, `QD-2`...). */
export function boardOf({
  lanes,
  id = MAIN_BOARD_ID,
  name = MAIN_BOARD_NAME,
}: BoardOfParams): BoardSeed {
  return {
    id,
    name,
    columns: lanes.map((lane) => ({
      id: lane.id,
      name: lane.name,
      cards: lane.cards,
    })),
  };
}
