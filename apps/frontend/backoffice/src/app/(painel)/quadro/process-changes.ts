import type { RunAction } from '@/shared/process/engine';

import type { BoardProcess } from './model/board';

export interface StartProcessChange {
  readonly cardId: string;
  /** Versão publicada que o card vai seguir, com o roteiro dela. */
  readonly process: BoardProcess;
  /** Quem iniciou, para a trilha da execução. */
  readonly by?: string;
}

export interface AdvanceProcessChange {
  readonly cardId: string;
  readonly action: RunAction;
  /** Quem agiu, para a trilha da execução. */
  readonly by?: string;
}

export interface DelegateStepChange {
  /** Card dono do processo. */
  readonly cardId: string;
  /** Ficha parada na etapa que o card filho vai executar. */
  readonly tokenId: string;
  /** Quem entregou a etapa, para a trilha da execução. */
  readonly by?: string;
}
