import type { TimelineEntry } from '@/shared/api/run-contract';
import { milestoneRefusalText } from './milestone-refusals';
import { isFilledText, isRecord } from './stored-values';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function stepOf(entry: TimelineEntry): string {
  const { stepName, step } = entry.body;
  return textOf(stepName) || textOf(step) || 'sem nome';
}

function withReason(text: string, reason: unknown): string {
  const shown = textOf(reason);
  return shown === '' ? text : `${text}: ${shown}`;
}

function startedText(entry: TimelineEntry): string {
  return entry.body.trigger === 'manual'
    ? 'Processo iniciado à mão no cartão'
    : 'Processo iniciado pela coluna do vínculo';
}

function decidedText(entry: TimelineEntry): string {
  const exits = entry.body.exits;
  const count = Array.isArray(exits) ? exits.length : 0;
  const path = count > 1 ? ', por mais de um caminho' : '';
  return `Etapa "${stepOf(entry)}" resolvida${path}`;
}

function settledText(entry: TimelineEntry): string {
  const milestone = textOf(entry.body.milestone);
  if (entry.body.result === 'applied') {
    return `Marco "${milestone}" aplicado: o cartão mudou de coluna`;
  }
  const reason = textOf(entry.body.reason);
  return withReason(
    `Marco "${milestone}" recusado pelo quadro`,
    milestoneRefusalText(reason) ?? reason,
  );
}

function closedText(entry: TimelineEntry): string {
  const { cause, outcome, reason } = entry.body;
  if (cause === 'cancelled') {
    return withReason('Processo cancelado', reason);
  }
  if (cause === 'failed') {
    return withReason('Falha ao executar', reason);
  }
  const label = isRecord(outcome) ? textOf(outcome.label) : '';
  return label === '' ? 'Processo concluído' : `Processo concluído: ${label}`;
}

function withdrawnText(entry: TimelineEntry): string {
  return entry.body.reason === 'interrupted'
    ? 'Etapa interrompida por uma exceção ou pelo prazo'
    : 'Etapa fechada: o caminho dela terminou';
}

function rejectedText(entry: TimelineEntry): string {
  return withReason('O processo recusou a decisão', entry.body.message);
}

type EntryText = (entry: TimelineEntry) => string;

const TEXTS: Readonly<Record<string, EntryText>> = {
  'run.started.v1': startedText,
  'task.dispatched.v1': (entry) =>
    `Etapa "${stepOf(entry)}" à espera de uma pessoa`,
  'run.step-decided.v1': decidedText,
  'card.milestone-requested.v1': (entry) =>
    `Marco "${textOf(entry.body.milestone)}" pedido ao quadro`,
  'run.milestone-settled.v1': settledText,
  'run.cancel-requested.v1': (entry) =>
    withReason('Cancelamento pedido', entry.body.reason),
  'run.pause-requested.v1': (entry) =>
    withReason('Pausa pedida', entry.body.reason),
  'run.resume-requested.v1': (entry) =>
    withReason('Retomada pedida', entry.body.reason),
  'run.paused.v1': () => 'Processo pausado',
  'run.resumed.v1': () => 'Processo retomado',
  'run.closed.v1': closedText,
  'run.decision-rejected.v1': rejectedText,
  'task.withdrawn.v1': withdrawnText,
};

/** O fato da linha do tempo da execução em uma frase para a tela; tipo desconhecido vira o próprio nome. */
export function timelineText(entry: TimelineEntry): string {
  const text = TEXTS[entry.type];
  return text === undefined ? entry.type : text(entry);
}
