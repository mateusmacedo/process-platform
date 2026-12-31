import type { useSuggestion } from '@/shared/hooks/use-suggestion';

const WORKING_PHASES: ReadonlySet<string> = new Set([
  'sending',
  'queued',
  'reading',
  'consulting',
  'assembling',
  'checking',
]);

export function isWorking(phase: string): boolean {
  return WORKING_PHASES.has(phase);
}

export function hasEndedWithoutAnswer(phase: string): boolean {
  return phase === 'failed' || phase === 'expired';
}

/**
 * Há um pedido ou uma proposta que a edição do desenho invalida.
 *
 * WHY: o pedido que terminou sem parte nenhuma já mostra o motivo da falha, e não há proposta a descartar.
 */
export function canBecomeStale({
  phase,
  hasParts,
}: Readonly<{ phase: string; hasParts: boolean }>): boolean {
  return phase !== 'idle' && (hasParts || !hasEndedWithoutAnswer(phase));
}

/** O motivo que a tela mostra quando o pedido não deu certo; vazio sem falha. */
export function failureTextOf({
  phase,
  errorMessage,
  failureMessage,
  phaseLabel,
}: ReturnType<typeof useSuggestion>): string {
  const ended = hasEndedWithoutAnswer(phase);
  return failureMessage ?? errorMessage ?? (ended ? phaseLabel : '');
}
