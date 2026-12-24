import { kindOf } from '../model/block-specs';
import type { BlockData, GraphNode } from '../model/blocks';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  errorNames,
  hasEventDefinitions,
} from '../model/declarations';
import {
  channelLabel,
  formatDateTime,
  formatDuration,
  formatSchedule,
  outcomeText,
} from '../model/fields';

function filled(value: string | undefined): value is string {
  return value !== undefined && value.trim() !== '';
}

export interface NodeDetailParams extends Pick<GraphNode, 'type' | 'data'> {
  /** De onde vêm os nomes dos erros que o Fim lança. */
  readonly declarations?: Declarations;
}

/** A informação principal de cada tipo, mostrada sob o nome no canvas; vazia quando o campo não foi preenchido. */
export function nodeDetail(node: NodeDetailParams): string {
  const { data, declarations = EMPTY_DECLARATIONS } = node;
  switch (kindOf(node)) {
    case 'start':
      return startDetail(data);
    case 'human-task':
      return filled(data.role) ? `Papel: ${data.role}` : '';
    case 'approval':
      return filled(data.role) ? `Aprovador: ${data.role}` : '';
    case 'automated-task':
      return filled(data.system) ? `Sistema: ${data.system}` : '';
    case 'send-message':
      return messageDetail(data);
    case 'wait-event':
      return data.deadline ? `Prazo: ${formatDuration(data.deadline)}` : '';
    case 'timer':
      return timerDetail(data);
    case 'exception':
      return exceptionDetail(data);
    case 'subprocess':
      return filled(data.goal) ? data.goal : '';
    case 'end':
      return endDetail(data, declarations);
    default:
      return filled(data.description) ? data.description : '';
  }
}

function messageDetail(data: BlockData): string {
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

function endDetail(data: BlockData, declarations: Declarations): string {
  const outcome = outcomeText(data);
  if (!hasEventDefinitions(data)) {
    return outcome;
  }
  const thrown = `Lança: ${errorNames(data, declarations)}`;
  return outcome === '' ? thrown : `${outcome} · ${thrown}`;
}

function timerDetail(data: BlockData): string {
  if (data.timerMode === 'until') {
    return data.until ? `Até ${formatDateTime(data.until)}` : '';
  }
  return data.duration ? `Espera ${formatDuration(data.duration)}` : '';
}

function exceptionDetail(data: BlockData): string {
  if (data.exceptionTrigger === 'timeout' && data.timeout) {
    return `Após ${formatDuration(data.timeout)}`;
  }
  return '';
}
