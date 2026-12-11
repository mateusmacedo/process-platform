import { useEffect, useRef } from 'react';

import type { RunData } from '@/shared/api/run-contract';

import type { BoardCard, CardRunRef } from '../model/board';

export interface CardBehindRunParams {
  readonly reserved: CardRunRef | undefined;
  readonly run: RunData | null;
}

/**
 * Diz se o card mostra o que a execução lida já desmente: o início pendente de uma execução que o `run` já conhece,
 * ou a reserva de uma execução encerrada, que o `board` libera.
 */
export function cardBehindRun({ reserved, run }: CardBehindRunParams): boolean {
  if (reserved === undefined || run === null) {
    return false;
  }
  if (reserved.runId !== run.runId) {
    return false;
  }
  return reserved.startPending || run.lifecycle === 'closed';
}

export interface UseCardRereadParams {
  readonly card: BoardCard;
  readonly run: RunData | null;
  readonly reread: (cardId: string) => void;
}

/**
 * Pede ao quadro a releitura do card quando a execução lida mudou de estado sem o card saber (começou ou terminou),
 * uma vez por leitura da execução.
 *
 * NOTE: a releitura do card não pede outra: se o `board` ainda não reagiu ao fim, o card segue atrasado até a próxima
 * leitura da execução (foco, ação ou "Ler de novo").
 */
export function useCardReread({
  card,
  run,
  reread,
}: UseCardRereadParams): void {
  const askedFor = useRef<RunData | null>(null);

  useEffect(() => {
    if (run === null || askedFor.current === run) {
      return;
    }
    if (!cardBehindRun({ reserved: card.run, run })) {
      return;
    }
    askedFor.current = run;
    reread(card.id);
  }, [card.id, card.run, run, reread]);
}
