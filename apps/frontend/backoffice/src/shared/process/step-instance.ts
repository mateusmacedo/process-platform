import type { DataRow } from './fields';
import type { DataItem } from './item-values';

/** Como as instâncias da etapa que se repete abrem: uma de cada vez ou ao mesmo tempo. */
export type RepetitionMode = 'sequential' | 'parallel';

export const REPETITION_MODES: readonly RepetitionMode[] = [
  'sequential',
  'parallel',
];

/** O que a instância trata, quando a etapa se repete por item de uma lista: um valor ou a linha de um grupo. */
export type InstanceItem = DataItem | DataRow;

/** Uma instância da etapa que se repete, como a simulação, a execução e a tarefa a trazem. */
export interface StepInstance {
  readonly mode: RepetitionMode;
  /** O número dela entre as que a etapa abre, a partir de 1. */
  readonly number: number;
  /** Quantas instâncias a etapa abre, se nada a encerrar antes. */
  readonly total: number;
  /** Só na repetição por item de uma lista. */
  readonly item?: InstanceItem;
}
