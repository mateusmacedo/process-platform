/**
 * Os fatos das escalações e dos sinais na linha do tempo da execução: o lançado, o capturado por uma borda, a
 * escalação sem captura e a que sobe para o processo que chamou a execução.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';

import { isFilledText } from './stored-values';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

/** A escalação pelo nome e, quando o fato traz, pelo código. */
function escalationOf(entry: TimelineEntry): string {
  const name = textOf(entry.body.escalationName);
  const code = textOf(entry.body.escalationCode);
  const shown = name === '' ? 'Escalação' : `Escalação "${name}"`;
  return code === '' ? shown : `${shown} (código ${code})`;
}

function signalOf(entry: TimelineEntry): string {
  const name = textOf(entry.body.signalName);
  return name === '' ? 'Sinal' : `Sinal "${name}"`;
}

function boundaryOf(entry: TimelineEntry): string {
  return textOf(entry.body.exceptionName) || 'sem nome';
}

function interruption(entry: TimelineEntry): string {
  return entry.body.interrupting === false
    ? ', sem interromper a atividade'
    : '';
}

const ORIGIN_TEXT: Readonly<Record<string, string>> = {
  event: 'pelo evento de lançamento',
  child: 'pelo processo chamado',
};

export function escalationThrownText(entry: TimelineEntry): string {
  const origin = ORIGIN_TEXT[textOf(entry.body.origin)];
  const by = origin === undefined ? '' : ` ${origin}`;
  return `${escalationOf(entry)} lançada na etapa "${stepOf(entry)}"${by}`;
}

export function escalationCaughtText(entry: TimelineEntry): string {
  const code = textOf(entry.body.escalationCode);
  const shown = code === '' ? 'Escalação' : `Escalação de código ${code}`;
  return `${shown} capturada pela borda "${boundaryOf(entry)}" na etapa "${stepOf(entry)}"${interruption(entry)}`;
}

export function escalationUnresolvedText(entry: TimelineEntry): string {
  return `${escalationOf(entry)} sem captura na etapa "${stepOf(entry)}": o caminho seguiu`;
}

export function escalationPropagatedText(entry: TimelineEntry): string {
  return `${escalationOf(entry)} sem captura aqui: sobe para o processo que chamou esta execução`;
}

export function signalThrownText(entry: TimelineEntry): string {
  return `${signalOf(entry)} lançado na etapa "${stepOf(entry)}"`;
}

export function signalCaughtText(entry: TimelineEntry): string {
  return `${signalOf(entry)} capturado pela borda "${boundaryOf(entry)}" na etapa "${stepOf(entry)}"${interruption(entry)}`;
}
