/**
 * Os fatos das mensagens na linha do tempo da execução: a espera que começa e a que é retirada, a mensagem enviada, a
 * capturada por uma borda, a que uma pessoa registrou e a recusada.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';

import { capturedBy } from './boundary-timeline-text';
import { retentionText } from './message-retention';
import { formatMoment } from './process-moment';
import { isFilledText } from './stored-values';
import { withdrawalText } from './wait-withdrawals';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

function messageOf(entry: TimelineEntry): string {
  const name = textOf(entry.body.messageName);
  return name === '' ? 'Mensagem' : `Mensagem "${name}"`;
}

/** As mensagens esperadas: "a mensagem "A"" ou "uma das mensagens "A" e "B"". */
function awaitedOf(entry: TimelineEntry): string {
  const { messageNames } = entry.body;
  const names = Array.isArray(messageNames)
    ? messageNames.filter(isFilledText).map((name) => `"${name}"`)
    : [];
  if (names.length === 0) {
    return 'uma mensagem';
  }
  const last = names.at(-1);
  return names.length === 1
    ? `a mensagem ${last}`
    : `uma das mensagens ${names.slice(0, -1).join(', ')} e ${last}`;
}

function waitStartedText(entry: TimelineEntry): string {
  const { dueAt } = entry.body;
  const due = typeof dueAt === 'string' ? formatMoment(dueAt) : '';
  const text = `Etapa "${stepOf(entry)}" esperando ${awaitedOf(entry)}`;
  return due === '' ? text : `${text}, prazo até ${due}`;
}

function caughtText(entry: TimelineEntry): string {
  return `${messageOf(entry)} capturada ${capturedBy({ entry })}`;
}

/** NOTE: a enviada só fica guardada quando nenhuma execução a espera, e a linha do tempo não diz se foi o caso. */
function sentText(entry: TimelineEntry): string {
  const text = `${messageOf(entry)} enviada na etapa "${stepOf(entry)}"`;
  const retention = retentionText(textOf(entry.body.retention));
  return retention === ''
    ? text
    : `${text}; se ninguém a esperar, fica guardada por ${retention}`;
}

/** NOTE: o fato da recusa diz o motivo sem o valor da chave, e o texto também não o mostra. */
const REJECTIONS: Readonly<Record<string, string>> = {
  run_closed: 'a execução já estava encerrada',
  activation_not_waiting: 'a etapa não esperava mais esta mensagem',
  correlation_mismatch:
    'ela é de outra execução, porque leva outro valor numa chave de correlação',
  key_not_extracted:
    'ela não traz um valor que sirva numa chave de correlação que deveria levar',
};

function rejectedText(entry: TimelineEntry): string {
  const reason = REJECTIONS[textOf(entry.body.reason)];
  const text = `${messageOf(entry)} recusada`;
  return reason === undefined ? text : `${text}: ${reason}`;
}

export const MESSAGE_TEXTS: Readonly<
  Record<string, (entry: TimelineEntry) => string>
> = {
  'run.message-wait-started.v1': waitStartedText,
  'run.message-wait-withdrawn.v1': (entry) =>
    withdrawalText('Espera da mensagem retirada', entry.body.reason),
  'run.message-sent.v1': sentText,
  'run.message-caught.v1': caughtText,
  'run.message-requested.v1': (entry) => `${messageOf(entry)} registrada`,
  'run.message-rejected.v1': rejectedText,
};
