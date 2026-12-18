import { ACTION_LABELS } from './automation-action-row';
import { type ActionType, TRIGGER_EVENTS } from './automation-draft';

/** Os valores que o `board` grava na situação de uma execução: `RAN`, `SKIPPED` e `FAILED`. */
const STATUS_LABELS = new Map<string, string>([
  ['RAN', 'Rodou'],
  ['SKIPPED', 'Não rodou'],
  ['FAILED', 'Falhou'],
]);

/** Os valores do resultado de uma ação: `APPLIED`, `IGNORED`, `SKIPPED` e `FAILED`. */
const OUTCOME_LABELS = new Map<string, string>([
  ['APPLIED', 'Aplicada'],
  ['IGNORED', 'Ignorada'],
  ['SKIPPED', 'Pulada'],
  ['FAILED', 'Falhou'],
]);

/** Os motivos de uma execução que não rodou, como o `board` os grava. */
const REASON_LABELS = new Map<string, string>([
  [
    'automation_chain_limit',
    'Parou no limite de encadeamento: o efeito disparou automações além da profundidade permitida.',
  ],
  ['automation_self_trigger', 'A automação não reage ao próprio efeito.'],
  ['condition_false', 'A condição deu falso: nenhuma ação rodou.'],
  [
    'condition_failed',
    'A condição não pôde ser calculada: nenhuma ação rodou.',
  ],
]);

/** O rótulo da situação; um valor desconhecido sai como veio. */
export function statusLabel(status: string): string {
  return STATUS_LABELS.get(status) ?? status;
}

/** O rótulo do resultado de uma ação; um valor desconhecido sai como veio. */
export function outcomeLabel(outcome: string): string {
  return OUTCOME_LABELS.get(outcome) ?? outcome;
}

/** O rótulo do motivo de uma execução; um motivo desconhecido sai como veio. */
export function reasonLabel(reason: string): string {
  return REASON_LABELS.get(reason) ?? reason;
}

/** O nome do gatilho que disparou a execução, pelo tipo do evento. */
export function eventLabel(eventType: string): string {
  const event = TRIGGER_EVENTS.find((item) => item.type === eventType);
  return event?.label ?? eventType;
}

/** O nome do tipo de ação, como o editor o mostra. */
export function actionKindLabel(kind: string): string {
  return ACTION_LABELS[kind as ActionType] ?? kind;
}

const WHEN_FORMAT = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'medium',
});

/** A data e a hora da execução no fuso da pessoa; um instante que não lê sai como veio. */
export function formatInstant(at: string): string {
  const instant = new Date(at);
  return Number.isNaN(instant.getTime()) ? at : WHEN_FORMAT.format(instant);
}
