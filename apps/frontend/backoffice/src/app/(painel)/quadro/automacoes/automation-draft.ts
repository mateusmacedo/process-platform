import type {
  AutomationActionData,
  AutomationDefinitionData,
  AutomationTemplateData,
} from '@/shared/api/automation-contract';
import type { BoardDetails } from '@/shared/api/board-contract';
import { fieldsOfSchema } from '../store/card-type-fields';

/** Os eventos que um gatilho de evento pode ouvir, com o texto da tela. */
export const TRIGGER_EVENTS = [
  { type: 'card.created', label: 'Cartão criado' },
  { type: 'card.moved', label: 'Cartão movido' },
  { type: 'card.archived', label: 'Cartão arquivado' },
  { type: 'task.decided', label: 'Tarefa decidida' },
  { type: 'run.closed', label: 'Processo encerrado' },
] as const;

export const TRIGGER_VERSION = 1;

/** A dica que a tela acrescenta a um modelo, pela chave dele (a descrição vem do serviço). */
const TEMPLATE_HINTS: Readonly<Record<string, string>> = {
  parentFollowsChildren:
    'Um por nível da hierarquia: para o avô acompanhar também, instale outra automação deste modelo.',
};

/** A descrição do modelo, com a dica da tela quando ele tem uma. */
export function templateHelpText(template: AutomationTemplateData): string {
  const hint = TEMPLATE_HINTS[template.key];
  return hint === undefined
    ? template.description
    : `${template.description} ${hint}`;
}

/** O tipo de ação que a tela oferece. `start_process` inicia o processo do vínculo escolhido (`value`). */
export type ActionType =
  | 'move_card'
  | 'assign_card'
  | 'add_label'
  | 'set_field'
  | 'start_process';

export type ActionSubject = 'EVENT_CARD' | 'PARENT_OF_EVENT_CARD';

/**
 * Uma ação no formulário, achatada: cada `type` usa só os campos dele. O alvo é `kind` mais `id` quando o alvo é fixo;
 * `value` e `field` valem só para `set_field`.
 */
export interface ActionDraft {
  readonly key: string;
  readonly type: ActionType;
  readonly subject: ActionSubject;
  readonly targetKind: string;
  readonly targetId: string;
  readonly field: string;
  readonly value: string;
}

/** O tipo de gatilho que a tela oferece: um evento do sistema, ou a agenda por intervalo. */
export type TriggerKind = 'event' | 'schedule';

/** A unidade do intervalo da agenda, com o rótulo do seletor e os segundos de cada uma. */
export const INTERVAL_UNITS = [
  { unit: 'minutes', label: 'minutos', seconds: 60 },
  { unit: 'hours', label: 'horas', seconds: 3600 },
  { unit: 'days', label: 'dias', seconds: 86400 },
] as const;

export type IntervalUnit = (typeof INTERVAL_UNITS)[number]['unit'];

export interface AutomationDraft {
  readonly name: string;
  readonly enabled: boolean;
  readonly triggerKind: TriggerKind;
  readonly eventType: string;
  readonly intervalValue: string;
  readonly intervalUnit: IntervalUnit;
  readonly sourceColumnId: string;
  readonly condition: string;
  readonly actions: readonly ActionDraft[];
}

/** O alvo de cada tipo de ação que a tela oferece, com o rótulo do seletor. */
export const TARGET_KINDS_BY_ACTION: Readonly<
  Record<
    ActionType,
    readonly { readonly kind: string; readonly label: string }[]
  >
> = {
  move_card: [
    { kind: 'fixed', label: 'Coluna fixa' },
    { kind: 'done', label: 'Coluna de conclusão' },
    { kind: 'event_card_column', label: 'Coluna atual do cartão do evento' },
  ],
  assign_card: [
    { kind: 'fixed', label: 'Pessoa fixa' },
    { kind: 'parent_assignee', label: 'Responsável do cartão pai' },
  ],
  add_label: [
    { kind: 'fixed', label: 'Etiqueta fixa' },
    { kind: 'parent_labels', label: 'Etiquetas do cartão pai' },
  ],
  set_field: [],
  start_process: [],
};

const FIXED_TARGET = 'fixed';

let nextKey = 0;

/** Uma chave estável para a linha de ação na tela; não vai para o serviço. */
export function newActionKey(): string {
  nextKey += 1;
  return `acao-${nextKey}`;
}

/** Uma ação nova do tipo pedido, com os valores padrão do tipo. */
export function emptyAction(type: ActionType): ActionDraft {
  const [first] = TARGET_KINDS_BY_ACTION[type];
  return {
    key: newActionKey(),
    type,
    subject: 'EVENT_CARD',
    targetKind: first?.kind ?? '',
    targetId: '',
    field: '',
    value: '',
  };
}

/** O rascunho de uma automação nova: ligada, sem nome, sem condição e com uma ação de movimento. */
export function emptyDraft(): AutomationDraft {
  return {
    name: '',
    enabled: true,
    triggerKind: 'event',
    eventType: TRIGGER_EVENTS[1].type,
    intervalValue: '1',
    intervalUnit: 'hours',
    sourceColumnId: '',
    condition: '',
    actions: [emptyAction('move_card')],
  };
}

/** Os segundos do intervalo digitado, ou `null` quando o valor não é um inteiro positivo. */
export function intervalSecondsOf(
  value: string,
  unit: IntervalUnit,
): number | null {
  const amount = Number(value.trim());
  if (!Number.isInteger(amount) || amount < 1) {
    return null;
  }
  const seconds =
    INTERVAL_UNITS.find((option) => option.unit === unit)?.seconds ?? 0;
  return amount * seconds;
}

/**
 * O intervalo gravado na unidade mais alta que o divide exatamente (dias, horas ou minutos), para a tela mostrar o
 * número que a pessoa escreveu.
 */
export function intervalOf(seconds: number): {
  value: string;
  unit: IntervalUnit;
} {
  const coarsest = [...INTERVAL_UNITS]
    .reverse()
    .find((option) => seconds % option.seconds === 0);
  const option = coarsest ?? INTERVAL_UNITS[0];
  return { value: String(seconds / option.seconds), unit: option.unit };
}

function targetOf(
  action: AutomationActionData,
): Pick<ActionDraft, 'targetKind' | 'targetId'> {
  return {
    targetKind: action.target?.kind ?? '',
    targetId: action.target?.id ?? '',
  };
}

function draftActionOf(
  action: AutomationActionData,
  index: number,
): ActionDraft {
  const type = action.type as ActionType;
  return {
    key: `acao-gravada-${index}`,
    type,
    subject:
      action.subject === 'PARENT_OF_EVENT_CARD'
        ? 'PARENT_OF_EVENT_CARD'
        : 'EVENT_CARD',
    ...targetOf(action),
    field: action.field ?? '',
    value: action.value ?? '',
  };
}

/** O rascunho da definição gravada ou de um modelo. */
export function draftOf(definition: AutomationDefinitionData): AutomationDraft {
  const { trigger } = definition;
  const interval = intervalOf(
    trigger.intervalSeconds ?? INTERVAL_UNITS[1].seconds,
  );
  return {
    name: definition.name,
    enabled: definition.enabled,
    triggerKind: trigger.kind === 'schedule' ? 'schedule' : 'event',
    eventType: trigger.type ?? TRIGGER_EVENTS[1].type,
    intervalValue: interval.value,
    intervalUnit: interval.unit,
    sourceColumnId: trigger.sourceColumnId ?? '',
    condition: definition.condition ?? '',
    actions: definition.actions.map((action, index) =>
      draftActionOf(action, index),
    ),
  };
}

function targetRef(action: ActionDraft): AutomationActionData['target'] {
  if (action.type === 'set_field' || action.type === 'start_process') {
    return null;
  }
  const id = action.targetKind === FIXED_TARGET ? action.targetId : null;
  return { kind: action.targetKind, id };
}

function actionDataOf(action: ActionDraft): AutomationActionData {
  if (action.type === 'set_field') {
    return {
      type: action.type,
      subject: action.subject,
      field: action.field,
      value: action.value,
      target: null,
    };
  }
  if (action.type === 'start_process') {
    return {
      type: action.type,
      subject: null,
      field: null,
      value: action.value,
      target: null,
    };
  }
  return {
    type: action.type,
    subject: action.subject,
    field: null,
    value: null,
    target: targetRef(action),
  };
}

function triggerOf(
  draft: AutomationDraft,
): AutomationDefinitionData['trigger'] {
  if (draft.triggerKind === 'schedule') {
    return {
      kind: 'schedule',
      type: null,
      version: null,
      intervalSeconds: intervalSecondsOf(
        draft.intervalValue,
        draft.intervalUnit,
      ),
      sourceColumnId: draft.sourceColumnId === '' ? null : draft.sourceColumnId,
    };
  }
  return {
    kind: 'event',
    type: draft.eventType,
    version: TRIGGER_VERSION,
    intervalSeconds: null,
    sourceColumnId: null,
  };
}

/**
 * A definição que o painel envia: o nome e o condicional sem espaços a mais, a condição ausente quando vazia (a
 * automação vale sempre) e as ações na ordem da tela.
 */
export function definitionOf(draft: AutomationDraft): AutomationDefinitionData {
  const condition = draft.condition.trim();
  return {
    name: draft.name.trim(),
    enabled: draft.enabled,
    trigger: triggerOf(draft),
    condition: condition === '' ? null : condition,
    actions: draft.actions.map(actionDataOf),
  };
}

/**
 * Os nomes dos campos dos tipos de cartão do quadro, sem repetição, na ordem em que os tipos os trazem. É a lista que
 * a ação de alterar campo oferece, a mesma que a tela do quadro usa para os campos de um cartão.
 */
export function fieldNamesOf(board: BoardDetails): string[] {
  const names: string[] = [];
  for (const cardType of board.cardTypes) {
    for (const field of fieldsOfSchema(cardType.fields)) {
      if (!names.includes(field.name)) {
        names.push(field.name);
      }
    }
  }
  return names;
}
