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

/** O motivo que a tela mostra quando o pedido não deu certo; vazio sem falha. */
export function failureTextOf({
  phase,
  errorMessage,
  failureMessage,
  phaseLabel,
}: ReturnType<typeof useSuggestion>): string {
  const ended = phase === 'failed' || phase === 'expired';
  return failureMessage ?? errorMessage ?? (ended ? phaseLabel : '');
}
