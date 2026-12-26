import type { FieldEntry } from './fields';
import type { FileReference } from './file-reference';

/** Separador dos ids num endereço de etapa; por isso um id de etapa não pode contê-lo. */
export const STEP_REF_SEPARATOR = '/';

export interface StepRefParams {
  /** Endereço do subprocesso que contém a etapa; sem ele, a etapa é da raiz. */
  readonly scope?: string;
  readonly id: string;
}

/**
 * Endereço da etapa `id` no desenho: os ids do caminho separados por `/`, do subprocesso mais externo até a etapa. Na
 * raiz é o próprio id; num subprocesso, o endereço dele seguido do id. É a forma do `step` que o `run` e a simulação do
 * `process` devolvem.
 */
export function stepRefOf(params: StepRefParams): string {
  const { scope, id } = params;
  return scope === undefined ? id : `${scope}${STEP_REF_SEPARATOR}${id}`;
}

/** Ids do caminho, do subprocesso mais externo até a etapa. */
export function stepRefPath(stepRef: string): readonly string[] {
  return stepRef.split(STEP_REF_SEPARATOR);
}

export interface ExitKeyParams {
  readonly stepRef: string;
  /** Id da saída ou, no desvio por exceção, o id da exceção. */
  readonly exitId: string;
}

/** Chave de uma saída percorrida: o endereço da etapa, `:` e o id da saída. */
export function exitKey(params: ExitKeyParams): string {
  const { stepRef, exitId } = params;
  return `${stepRef}:${exitId}`;
}

/** Estado de uma etapa no diagrama: em curso, esperando os outros caminhos numa junção, ou já concluída. */
export type StepState = 'active' | 'waiting' | 'done';

/**
 * O andamento de um Laço (as passagens contadas e o máximo), de um "para cada" (os itens concluídos e o total) ou da
 * etapa que se repete (as instâncias que já terminaram e o total).
 */
export interface StepProgress {
  readonly done: number;
  readonly total: number;
}

/**
 * O que o diagrama marca: o estado de cada etapa alcançada, as saídas percorridas e o andamento dos Laços e dos "para
 * cada".
 */
export interface StepStates {
  /**
   * Estado de cada etapa por onde a execução passou, pelo endereço (`stepRefOf`); etapa sem estado ainda não foi
   * alcançada.
   */
  readonly states: ReadonlyMap<string, StepState>;
  /** Saídas e exceções já percorridas, pela chave de `exitKey`, para destacar as conexões do diagrama. */
  readonly takenExits: ReadonlySet<string>;
  /**
   * Andamento de cada Laço com contagem em curso e de cada "para cada" com itens, pelo endereço; o Laço que zerou não
   * aparece, e a execução gravada antes do campo não tem nenhum.
   */
  readonly progress?: ReadonlyMap<string, StepProgress>;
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
  | 'milestone'
  | 'loop'
  | 'error-thrown'
  | 'error-caught'
  | 'escalation-thrown'
  | 'escalation-caught'
  | 'escalation-unresolved'
  | 'signal-thrown'
  | 'signal-caught'
  | 'message-sent'
  | 'message-caught'
  | 'boundary-triggered'
  | 'activity-cancelled'
  | 'terminated'
  | 'withdrawn'
  | 'repetition'
  | 'race-won'
  | 'race-lost';

/** Um registro do que aconteceu numa etapa, como o painel do diagrama o mostra. */
export interface RunEvent {
  readonly at: string;
  readonly kind: RunEventKind;
  readonly stepRef?: string;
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
  /** Os arquivos do valor, para baixar. */
  readonly files?: readonly FileReference[];
  /** O aviso ao lado do valor, como o do campo que ficou sem a conferência na API. */
  readonly mark?: string;
}
