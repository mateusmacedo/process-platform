/**
 * Os fatos dos erros do processo na linha do tempo da execução: o erro lançado, o capturado por uma borda e o que sobe
 * para o processo que chamou a execução.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';

import { capturedBy, INTERRUPTED } from './boundary-timeline-text';
import { isFilledText } from './stored-values';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

/** O erro pelo nome e, quando o fato traz, pelo código. */
function errorOf(entry: TimelineEntry): string {
  const name = textOf(entry.body.errorName);
  const code = textOf(entry.body.errorCode);
  const shown = name === '' ? 'Erro' : `Erro "${name}"`;
  return code === '' ? shown : `${shown} (código ${code})`;
}

const ORIGIN_TEXT: Readonly<Record<string, string>> = {
  event: 'pelo Fim de erro',
  activity: 'pela falha da atividade',
  child: 'pelo processo chamado',
};

export function errorThrownText(entry: TimelineEntry): string {
  const origin = ORIGIN_TEXT[textOf(entry.body.origin)];
  const by = origin === undefined ? '' : ` ${origin}`;
  return `${errorOf(entry)} lançado na etapa "${stepOf(entry)}"${by}`;
}

export function errorCaughtText(entry: TimelineEntry): string {
  const code = textOf(entry.body.errorCode);
  const shown = code === '' ? 'Erro' : `Erro de código ${code}`;
  const by = capturedBy({ entry, accepts: 'qualquer erro' });
  return `${shown} capturado ${by}${INTERRUPTED}`;
}

export function errorPropagatedText(entry: TimelineEntry): string {
  return `${errorOf(entry)} sem captura aqui: sobe para o processo que chamou esta execução`;
}
