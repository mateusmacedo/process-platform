import { cilSitemap } from '@coreui/icons';
import CIcon from '@coreui/icons-react';

import type { BoardCard } from './model/board';

const NEUTRAL_BADGE = 'bg-body-secondary text-body border';

/** O que o selo diz do card: o processo em curso, o início pedido ou a etapa de outro card que ele executa. */
function badgeTextOf(card: BoardCard): string | null {
  if (card.run?.startPending) {
    return 'Início do processo pendente';
  }
  if (card.run) {
    return 'Processo em curso';
  }
  if (card.delegatedTaskId) {
    return 'Etapa delegada';
  }
  return null;
}

/** Se o card tem algo de processo para o selo mostrar. */
export function hasProcessBadge(card: BoardCard): boolean {
  return badgeTextOf(card) !== null;
}

export interface ProcessBadgeProps {
  readonly card: BoardCard;
}

/**
 * Selo do processo do card, na face do card e na lista, com o que o quadro sabe do card: o processo em curso, o
 * início pedido ou a etapa delegada. O que a execução diz (etapa, pausa, desfecho) fica na seção de processo do card.
 */
export function ProcessBadge({ card }: Readonly<ProcessBadgeProps>) {
  const text = badgeTextOf(card);
  if (text === null) {
    return null;
  }
  return (
    <span className={`badge kanban-card__process ${NEUTRAL_BADGE}`}>
      <CIcon icon={cilSitemap} size="sm" className="me-1" aria-hidden="true" />
      {text}
    </span>
  );
}
