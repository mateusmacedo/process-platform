/** O tempo no meio do fluxo e o término na simulação: o que a etapa aberta espera e o que a trilha conta. */
import type { BoundaryClock } from './process-simulation-boundary-contract';

/** O tempo que a etapa espera, com a expressão já calculada: a data, a duração ou a repetição, em ISO 8601. */
export type FlowTimer = Omit<BoundaryClock, 'occurrence'>;

/** Um Fim de término encerrou o nível em que está. */
export interface ScopeTerminatedEffect {
  readonly type: 'scope-terminated';
  /** O endereço do subprocesso encerrado; `null` quando o término é do processo inteiro. */
  readonly scope: string | null;
  /** O endereço do Fim. */
  readonly step: string;
  readonly name: string;
  /** As atividades automáticas em curso que o término mandou cancelar. */
  readonly cancelledActivities: readonly string[];
  readonly cancelledSteps: number;
  /** Os itens do "para cada" que não terminaram. */
  readonly cancelledItems: number;
  /** Os caminhos que ainda não tinham chegado à etapa seguinte. */
  readonly droppedArrivals: number;
}
