import { stepFieldName } from '@/shared/process/field-keys';

import { kindOf } from '../model/block-specs';
import type { BlockData, GraphNode } from '../model/blocks';
import {
  type Declarations,
  definitionsOf,
  EMPTY_DECLARATIONS,
  type EventDefinition,
  hasEventDefinitions,
} from '../model/declarations';
import {
  declaredName,
  definitionName,
  definitionsSummary,
  summaryOf,
  uniformType,
} from '../model/event-types';
import { exceptionTriggerText } from '../model/exceptions';
import {
  channelLabel,
  formatDuration,
  formatSchedule,
  outcomeText,
} from '../model/fields';
import { flowTimerText } from '../model/timer-definition';

function filled(value: string | undefined): value is string {
  return value !== undefined && value.trim() !== '';
}

export interface NodeDetailParams extends Pick<GraphNode, 'type' | 'data'> {
  /** De onde vêm os nomes do que os eventos lançam e recebem e das mensagens das tarefas. */
  readonly declarations?: Declarations;
}

/** A informação principal de cada tipo, mostrada sob o nome no canvas; vazia quando o campo não foi preenchido. */
export function nodeDetail(node: NodeDetailParams): string {
  const { data, declarations = EMPTY_DECLARATIONS } = node;
  const messageName = taskMessageName(node);
  switch (kindOf(node)) {
    case 'start':
      return startDetail(data);
    case 'human-task':
      return filled(data.role) ? `Papel: ${data.role}` : '';
    case 'approval':
      return filled(data.role) ? `Aprovador: ${data.role}` : '';
    case 'automated-task':
      return filled(data.system) ? `Sistema: ${data.system}` : '';
    case 'script-task':
      return resultsDetail(data) || (data.description ?? '');
    case 'send-message':
      return messageName === '' ? channelDetail(data) : `Envia: ${messageName}`;
    case 'receive-task':
      return messageName === '' ? '' : `Espera: ${messageName}`;
    case 'wait-event':
      return waitDetail(data, declarations);
    case 'throw-event':
      return throwDetail(data, declarations) || (data.description ?? '');
    case 'timer':
      return timerDetail(data, declarations);
    case 'exception':
      return exceptionTriggerText({ data, declarations });
    case 'subprocess':
      return filled(data.goal) ? data.goal : '';
    case 'end':
      return endDetail(data, declarations);
    default:
      return filled(data.description) ? data.description : '';
  }
}

/** Sem as definições do processo, não há como dizer o nome da mensagem, e o bloco não mostra um nome errado. */
function taskMessageName({ data, declarations }: NodeDetailParams): string {
  const ref = data.messageRef;
  return ref === undefined || declarations === undefined
    ? ''
    : declaredName({ type: 'message', ref, declarations });
}

function resultsDetail({ fields = [] }: BlockData): string {
  const names = fields.map((field, index) =>
    stepFieldName({ field, position: index + 1 }),
  );
  return names.length === 0 ? '' : `Calcula: ${names.join(', ')}`;
}

function channelDetail(data: BlockData): string {
  if (!data.channel) {
    return '';
  }
  const channel = channelLabel(data.channel);
  return filled(data.recipient) ? `${channel} para ${data.recipient}` : channel;
}

function startDetail(data: BlockData): string {
  if (data.trigger === 'schedule' && data.schedule) {
    return formatSchedule(data.schedule);
  }
  if (data.trigger === 'message' && filled(data.triggerMessage)) {
    return `Ao receber: ${data.triggerMessage}`;
  }
  return '';
}

function joined(parts: readonly string[]): string {
  return parts.filter((part) => part !== '').join(' · ');
}

/** O desfecho, o que o Fim lança e o término, que não é lançado para ninguém. */
function endDetail(data: BlockData, declarations: Declarations): string {
  const definitions = definitionsOf(data, declarations);
  const thrown = definitions.filter(
    (definition) => definition.type !== 'terminate',
  );
  return joined([
    outcomeText(data),
    thrownDetail(thrown, declarations),
    thrown.length === definitions.length ? '' : 'Encerra tudo',
  ]);
}

function thrownDetail(
  definitions: readonly EventDefinition[],
  declarations: Declarations,
): string {
  return definitions.length === 0
    ? ''
    : `Lança: ${thrownText(definitions, declarations)}`;
}

/** Só com erros, os nomes bastam; com escalação, sinal ou mensagem, cada trecho diz o tipo. */
function thrownText(
  definitions: readonly EventDefinition[],
  declarations: Declarations,
): string {
  if (uniformType(definitions) !== 'error') {
    return summaryOf(definitions, declarations);
  }
  return definitions
    .map((definition) => definitionName(definition, declarations))
    .join(', ');
}

/** O que o bloco lança; o que não lança nada só registra o marco. */
function throwDetail(data: BlockData, declarations: Declarations): string {
  if (hasEventDefinitions(data)) {
    return thrownDetail(definitionsOf(data, declarations), declarations);
  }
  return filled(data.milestone) ? `Marco: ${data.milestone}` : '';
}

function waitDetail(data: BlockData, declarations: Declarations): string {
  return joined([
    hasEventDefinitions(data)
      ? `Recebe: ${definitionsSummary(data, declarations)}`
      : '',
    data.deadline ? `Prazo: ${formatDuration(data.deadline)}` : '',
  ]);
}

function timerDetail(data: BlockData, declarations: Declarations): string {
  const definition = definitionsOf(data, declarations).find(
    (candidate) => candidate.type === 'timer',
  );
  return definition === undefined ? '' : flowTimerText(definition);
}
