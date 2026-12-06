import type { Notify } from './board-notices';
import { type BoardLane, laneCardCount } from './model/board';
import { lockedLaneOf } from './model/lane-state';
import { fullLaneOf } from './model/lanes';

/** Mudança que mexe num card e, às vezes, o leva para outra coluna. */
export interface LockCheck {
  readonly cardId: string;
  /** Coluna de destino, quando o card muda de coluna. */
  readonly laneId?: string;
}

/** Avisa e devolve `true` quando a coluna do card, ou a de destino, está bloqueada, ou quando o destino está cheio. */
export type LockWarning = (change: LockCheck) => boolean;

export interface LockWarningParams {
  readonly lanes: readonly BoardLane[];
  readonly notify: Notify;
}

export function lockWarning(params: LockWarningParams): LockWarning {
  return (change) => {
    const locked = lockedLaneOf({ lanes: params.lanes, ...change });
    if (locked) {
      params.notify({
        color: 'warning',
        text: `A coluna ${locked.title} está bloqueada: libere a coluna para mudar os cards dela.`,
      });
      return true;
    }
    const full =
      change.laneId === undefined
        ? undefined
        : fullLaneOf({ lanes: params.lanes, ...change, laneId: change.laneId });
    if (!full) {
      return false;
    }
    params.notify({
      color: 'warning',
      text: `A coluna ${full.title} está com ${laneCardCount(full)} de ${full.wipLimit} cards: o card continua onde está.`,
    });
    return true;
  };
}
