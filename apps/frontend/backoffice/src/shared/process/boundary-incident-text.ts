import type {
  IncidentCause,
  IncidentResolutionKind,
} from '@/shared/api/run-incident-contract';

import type { UnknownRecord } from './stored-values';

/** O começo do id da ativação que o `run` dá a estas intervenções (`Incidents.CLOCK_PREFIX` no `run-worker`). */
const CLOCK_ACTIVATION_PREFIX = 'boundary-';

const CLOCK_CAUSES: ReadonlySet<IncidentCause> = new Set([
  'timer-not-evaluated',
  'history-limit',
]);

/** A intervenção é da repetição de um evento de borda: quem parou foi a repetição, e a etapa segue aberta. */
export function isBoundaryClockCause(cause: IncidentCause): boolean {
  return CLOCK_CAUSES.has(cause);
}

/** O que uma resolução faz com a repetição, na lista de escolhas, na ajuda dela e na linha do tempo. */
export interface ClockResolutionText {
  readonly label: string;
  readonly help: string;
  readonly asked: string;
  readonly done: string;
}

/** WHY: a etapa segue aberta, então "repetir a etapa" e "pular a etapa" não descrevem o que estas resoluções fazem. */
const CLOCK_RESOLUTIONS: ReadonlyMap<string, ClockResolutionText> = new Map([
  [
    'retry',
    {
      label: 'Tentar repetir de novo',
      help: 'O processo confere outra vez se o evento de borda pode voltar a se repetir. A atividade não é refeita.',
      asked: 'tentar de novo a repetição do evento de borda',
      done: 'repetição do evento de borda tentada de novo',
    },
  ],
  [
    'skip',
    {
      label: 'Seguir sem o evento de borda',
      help: 'O evento de borda não dispara, e a atividade segue como está.',
      asked: 'seguir sem o evento de borda',
      done: 'a atividade segue sem o evento de borda',
    },
  ],
]);

export interface ClockResolutionParams {
  readonly kind: IncidentResolutionKind;
  readonly cause: IncidentCause;
}

/** O texto da resolução na intervenção da repetição; `undefined` nas outras intervenções. */
export function clockResolutionText({
  kind,
  cause,
}: ClockResolutionParams): ClockResolutionText | undefined {
  return isBoundaryClockCause(cause) ? CLOCK_RESOLUTIONS.get(kind) : undefined;
}

/**
 * O texto da resolução num registro da linha do tempo; `undefined` nas outras intervenções.
 *
 * WHY: o registro da resolução não traz a causa, e o id da ativação é o que diz que a intervenção é da repetição.
 */
export function recordedClockResolution({
  activationId,
  kind,
}: UnknownRecord): ClockResolutionText | undefined {
  const onClock =
    typeof activationId === 'string' &&
    activationId.startsWith(CLOCK_ACTIVATION_PREFIX);
  return onClock && typeof kind === 'string'
    ? CLOCK_RESOLUTIONS.get(kind)
    : undefined;
}
