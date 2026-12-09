import type { ProcessPlan } from './plan';

/** Versão publicada de um processo, como o diagrama da execução a lê. Depois de publicada, não muda. */
export interface ProcessVersion {
  /** Número da versão, a partir de 1. */
  readonly version: number;
  /** Quando foi publicada (ISO 8601). */
  readonly publishedAt: string;
  /** Texto do documento do editor como foi publicado. */
  readonly documentText: string;
  /** Roteiro compilado do documento, que as execuções seguem. */
  readonly plan: ProcessPlan;
}
