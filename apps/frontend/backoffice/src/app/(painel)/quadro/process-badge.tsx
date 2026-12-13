import { cilSitemap } from '@coreui/icons';
import CIcon from '@coreui/icons-react';

import type { BoardCard } from './model/board';

const NEUTRAL_BADGE = 'bg-body-secondary text-body border';
const WAITING_BADGE = 'bg-info-subtle text-info-emphasis border border-info';
const EXPIRED_BADGE = 'text-bg-danger';

interface BadgeLook {
  readonly text: string;
  readonly style: string;
}

/**
 * O que o selo diz do card: a espera por vaga na coluna do marco, o processo em curso, o início pedido ou a etapa de
 * outro card que ele executa.
 */
function badgeOf(card: BoardCard): BadgeLook | null {
  if (card.capacityWait?.state === 'expired') {
    return { text: 'Vaga não abriu no prazo', style: EXPIRED_BADGE };
  }
  if (card.capacityWait) {
    return { text: 'Aguardando vaga', style: WAITING_BADGE };
  }
  if (card.run?.startPending) {
    return { text: 'Início do processo pendente', style: NEUTRAL_BADGE };
  }
  if (card.run) {
    return { text: 'Processo em curso', style: NEUTRAL_BADGE };
  }
  if (card.delegatedTaskId) {
    return { text: 'Etapa delegada', style: NEUTRAL_BADGE };
  }
  return null;
}

/** Se o card tem algo de processo para o selo mostrar. */
export function hasProcessBadge(card: BoardCard): boolean {
  return badgeOf(card) !== null;
}

export interface ProcessBadgeProps {
  readonly card: BoardCard;
}

/**
 * Selo do processo do card, na face do card e na lista, com o que o quadro sabe do card: a espera por vaga na coluna
 * do marco (e o prazo vencido), o processo em curso, o início pedido ou a etapa delegada. O que a execução diz (etapa,
 * pausa, desfecho) e a ocupação da coluna ficam na seção de processo do card.
 */
export function ProcessBadge({ card }: Readonly<ProcessBadgeProps>) {
  const badge = badgeOf(card);
  if (badge === null) {
    return null;
  }
  return (
    <span className={`badge kanban-card__process ${badge.style}`}>
      <CIcon icon={cilSitemap} size="sm" className="me-1" aria-hidden="true" />
      {badge.text}
    </span>
  );
}
