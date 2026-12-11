import type { FieldEntry } from './fields';

/**
 * Endereço de uma etapa no desenho: os ids do caminho separados por `/`, do subprocesso mais externo até a etapa. Na
 * raiz é o próprio id do bloco. É a forma do `step` que o `run` e a simulação do `process` devolvem.
 */
export type StepRef = string;

/** Separador dos ids num endereço de etapa; por isso um id de etapa não pode contê-lo. */
export const STEP_REF_SEPARATOR = '/';

/** Chave de uma saída percorrida: o endereço da etapa, `:` e o id da saída. */
export type ExitKey = string;

export interface StepRefParams {
  /** Endereço do subprocesso que contém a etapa; sem ele, a etapa é da raiz. */
  readonly scope?: StepRef;
  readonly id: string;
}

/** Endereço da etapa `id`: o próprio id na raiz ou, num subprocesso, o endereço dele seguido do id. */
export function stepRefOf(params: StepRefParams): StepRef {
  const { scope, id } = params;
  return scope === undefined ? id : `${scope}${STEP_REF_SEPARATOR}${id}`;
}

/** Ids do caminho, do subprocesso mais externo até a etapa. */
export function stepRefPath(stepRef: StepRef): readonly string[] {
  return stepRef.split(STEP_REF_SEPARATOR);
}

export interface ExitKeyParams {
  readonly stepRef: StepRef;
  /** Id da saída ou, no desvio por exceção, o id da exceção. */
  readonly exitId: string;
}

export function exitKey(params: ExitKeyParams): ExitKey {
  const { stepRef, exitId } = params;
  return `${stepRef}:${exitId}`;
}

/** Estado de uma etapa no diagrama: em curso, esperando os outros caminhos numa junção, ou já concluída. */
export type StepState = 'active' | 'waiting' | 'done';

/** O que o diagrama marca: o estado de cada etapa alcançada e as saídas percorridas. */
export interface StepStates {
  /** Estado de cada etapa por onde a execução passou; etapa sem estado ainda não foi alcançada. */
  readonly states: ReadonlyMap<StepRef, StepState>;
  /** Saídas e exceções já percorridas, para destacar as conexões do diagrama. */
  readonly takenExits: ReadonlySet<ExitKey>;
}

export type RunEventKind =
  | 'started'
  | 'step'
  | 'choice'
  | 'approval'
  | 'event'
  | 'path-ended'
  | 'finished'
  | 'cancelled'
  | 'delegated'
  | 'rule'
  | 'paused'
  | 'resumed'
  | 'milestone';

/** Um registro do que aconteceu numa etapa, como o painel do diagrama o mostra. */
export interface RunEvent {
  readonly at: string;
  readonly kind: RunEventKind;
  readonly stepRef?: StepRef;
  /** Nome da etapa ou, sem etapa, do que aconteceu. */
  readonly label: string;
  /** Ramo escolhido, desfecho ou observação, como "antes do previsto". */
  readonly detail?: string;
  /** Observação de quem agiu. */
  readonly note?: string;
  readonly by?: string;
  readonly values?: readonly FieldEntry[];
}

/** Um dado que a etapa deixou para as seguintes, como o painel do diagrama o mostra. */
export interface DataEntry {
  readonly label: string;
  readonly value: string;
}
