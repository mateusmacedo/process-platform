import {
  isFilledText,
  isPositiveInteger,
  isRecord,
  isTimestamp,
  knownOption,
} from '@/shared/process/stored-values';

/** O que dispara o evento de borda. */
export type BoundaryTrigger =
  | 'timer'
  | 'message'
  | 'signal'
  | 'error'
  | 'escalation';

const TRIGGERS: readonly BoundaryTrigger[] = [
  'timer',
  'message',
  'signal',
  'error',
  'escalation',
];

/** Um evento de borda que ainda pode disparar na execução. */
export interface RunBoundary {
  /** O endereço da etapa a que o evento está preso, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly id: string;
  /** Vazio no evento sem nome no desenho. */
  readonly name: string;
  /** Sem ele, o painel não conhece o gatilho que o serviço informou. */
  readonly trigger?: BoundaryTrigger;
  readonly interrupting: boolean;
  /** Quando o tempo vence (ISO 8601); só no evento de tempo. */
  readonly dueAt?: string;
  /** A ocorrência que o relógio espera, a partir de 1; só no tempo que se repete. */
  readonly occurrence?: number;
  /** Quantas ocorrências são; sem ele, a repetição não tem fim. */
  readonly occurrences?: number;
}

/**
 * Lê um evento de borda armado do contrato do `run`; `null` quando falta o endereço, o id ou se ele interrompe.
 *
 * WHY: o gatilho que o painel não conhece não esconde o evento, que continua armado e a pessoa precisa saber dele.
 */
export function toRunBoundary(value: unknown): RunBoundary | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.step) ||
    !isFilledText(value.id) ||
    typeof value.interrupting !== 'boolean'
  ) {
    return null;
  }
  return {
    step: value.step,
    id: value.id,
    name: isFilledText(value.name) ? value.name : '',
    trigger: knownOption({ value: value.trigger, options: TRIGGERS }),
    interrupting: value.interrupting,
    dueAt: isTimestamp(value.dueAt) ? value.dueAt : undefined,
    occurrence: isPositiveInteger(value.occurrence)
      ? value.occurrence
      : undefined,
    occurrences: isPositiveInteger(value.occurrences)
      ? value.occurrences
      : undefined,
  };
}
