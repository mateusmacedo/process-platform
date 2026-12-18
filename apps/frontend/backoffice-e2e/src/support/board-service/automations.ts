import type { AutomationRecord, JsonObject } from './records';

/** A condição dos modelos que só valem para cartão filho, a mesma do catálogo do serviço `board`. */
const CHILD_CONDITION = 'entrada.cartao.pai != ""';

/** O pai com todos os filhos na conclusão, a mesma condição do catálogo do serviço `board`. */
const ALL_CHILDREN_DONE_CONDITION =
  'entrada.cartao.pai != "" && entrada.cartao.irmaos.total > 0 && entrada.cartao.irmaos.total == entrada.cartao.irmaos.concluidos';

/** O processo terminou por conclusão, a mesma condição do catálogo do serviço `board`. */
const PROCESS_COMPLETED_CONDITION = 'entrada.evento.causa == "completed"';

/**
 * Os quatro modelos pré-definidos do `board` (`AutomationTemplate.catalog()`), na mesma ordem e com as mesmas ações: o
 * simulado devolve o que o serviço devolveria.
 */
export const AUTOMATION_TEMPLATES: readonly JsonObject[] = [
  {
    key: 'parentFollowsChildren',
    name: 'Pai acompanha os filhos',
    description:
      'O cartão pai vai para a coluna de conclusão quando todos os filhos já estão lá.',
    definition: {
      name: 'Pai acompanha os filhos',
      enabled: true,
      trigger: { kind: 'event', type: 'card.moved', version: 1 },
      condition: ALL_CHILDREN_DONE_CONDITION,
      actions: [
        {
          type: 'move_card',
          subject: 'PARENT_OF_EVENT_CARD',
          target: { kind: 'done' },
        },
      ],
    },
  },
  {
    key: 'parentFollowsArchivedChildren',
    name: 'Pai segue os filhos arquivados',
    description:
      'O cartão pai vai para a coluna de conclusão quando o último filho pendente é arquivado.',
    definition: {
      name: 'Pai segue os filhos arquivados',
      enabled: true,
      trigger: { kind: 'event', type: 'card.archived', version: 1 },
      condition: ALL_CHILDREN_DONE_CONDITION,
      actions: [
        {
          type: 'move_card',
          subject: 'PARENT_OF_EVENT_CARD',
          target: { kind: 'done' },
        },
      ],
    },
  },
  {
    key: 'processEndMovesCard',
    name: 'Fim do processo move o cartão',
    description:
      'O cartão vai para a coluna de conclusão quando o processo termina por conclusão.',
    definition: {
      name: 'Fim do processo move o cartão',
      enabled: true,
      trigger: { kind: 'event', type: 'run.closed', version: 1 },
      condition: PROCESS_COMPLETED_CONDITION,
      actions: [
        {
          type: 'move_card',
          subject: 'EVENT_CARD',
          target: { kind: 'done' },
        },
      ],
    },
  },
  {
    key: 'childInherits',
    name: 'Filho herda do pai',
    description:
      'O filho recebe o responsável e as etiquetas do pai ao ser criado.',
    definition: {
      name: 'Filho herda do pai',
      enabled: true,
      trigger: { kind: 'event', type: 'card.created', version: 1 },
      condition: CHILD_CONDITION,
      actions: [
        {
          type: 'assign_card',
          subject: 'EVENT_CARD',
          target: { kind: 'parent_assignee' },
        },
        {
          type: 'add_label',
          subject: 'EVENT_CARD',
          target: { kind: 'parent_labels' },
        },
      ],
    },
  },
];

export interface AutomationSeed {
  readonly boardId: string;
  readonly id?: string;
  readonly name: string;
  readonly enabled?: boolean;
  readonly actor?: string;
}

/**
 * Uma automação já gravada no quadro, de movimento de cartão ao concluir, para o estado inicial de um teste. Os
 * campos de gravação saem preenchidos com a pessoa e a revisão 1, como uma criação feita pelo painel.
 */
export function automationSeed({
  boardId,
  id = 'aut-seed-1',
  name,
  enabled = true,
  actor = 'pessoa-seed',
}: AutomationSeed): AutomationRecord {
  const at = '2026-12-17T12:00:00.000Z';
  return {
    id,
    boardId,
    name,
    enabled,
    trigger: { kind: 'event', type: 'card.moved', version: 1 },
    actions: [
      { type: 'move_card', subject: 'EVENT_CARD', target: { kind: 'done' } },
    ],
    revision: 1,
    createdAt: at,
    createdBy: actor,
    updatedAt: at,
    updatedBy: actor,
  };
}
