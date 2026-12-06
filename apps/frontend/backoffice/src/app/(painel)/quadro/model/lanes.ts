import { type BoardLane, laneCardCount } from './board';

export type LaneDirection = 'left' | 'right';

/** Dados da coluna que entra no quadro. */
export interface NewLaneData {
  readonly id: string;
  readonly title: string;
}

export interface AddLaneParams {
  readonly lanes: readonly BoardLane[];
  readonly lane: NewLaneData;
}

/** Acrescenta a coluna no fim do quadro; nome vazio não cria nada. */
export function addLane(params: AddLaneParams): readonly BoardLane[] {
  const { lanes, lane } = params;
  const title = lane.title.trim();
  if (!title) {
    return lanes;
  }
  return [...lanes, { id: lane.id, title, cards: [] }];
}

export interface RenameLaneParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly title: string;
}

/** Troca o nome da coluna; nome vazio mantém o anterior. */
export function renameLane(params: RenameLaneParams): readonly BoardLane[] {
  const { lanes, laneId } = params;
  const title = params.title.trim();
  const lane = lanes.find((candidate) => candidate.id === laneId);
  if (!lane || !title || lane.title === title) {
    return lanes;
  }
  return lanes.map((candidate) =>
    candidate.id === laneId ? { ...candidate, title } : candidate,
  );
}

export interface RemoveLaneParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly moveCardsTo?: string;
}

/**
 * Exclui a coluna e leva os cards dela para o fim de `moveCardsTo`. A última coluna do quadro não sai, e a coluna com
 * cards só sai com um destino válido.
 */
export function removeLane(params: RemoveLaneParams): readonly BoardLane[] {
  const { lanes, laneId, moveCardsTo } = params;
  const lane = lanes.find((candidate) => candidate.id === laneId);
  if (!lane || lanes.length === 1) {
    return lanes;
  }
  const remaining = lanes.filter((candidate) => candidate.id !== laneId);
  if (lane.cards.length === 0) {
    return remaining;
  }
  if (!remaining.some((candidate) => candidate.id === moveCardsTo)) {
    return lanes;
  }
  return remaining.map((candidate) =>
    candidate.id === moveCardsTo
      ? { ...candidate, cards: [...candidate.cards, ...lane.cards] }
      : candidate,
  );
}

export interface MoveLaneParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly toIndex: number;
}

/** Devolve o quadro com a coluna na posição `toIndex`, contada sem ela; fora da faixa, vai para a ponta mais próxima. */
export function moveLane(params: MoveLaneParams): readonly BoardLane[] {
  const { lanes, laneId } = params;
  const fromIndex = lanes.findIndex((lane) => lane.id === laneId);
  const lane = lanes[fromIndex];
  if (!lane) {
    return lanes;
  }
  const remaining = lanes.filter((candidate) => candidate.id !== laneId);
  const toIndex = Math.min(Math.max(params.toIndex, 0), remaining.length);
  if (toIndex === fromIndex) {
    return lanes;
  }
  return [...remaining.slice(0, toIndex), lane, ...remaining.slice(toIndex)];
}

export interface LaneSlotToIndexParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly slot: number;
}

/**
 * Converte a fenda onde a coluna foi solta (antes da coluna na posição `slot`, como aparece na tela) na posição final
 * do `moveLane`. À direita da origem, a fenda conta a própria coluna e perde uma posição.
 */
export function laneSlotToIndex(params: LaneSlotToIndexParams): number {
  const { lanes, laneId, slot } = params;
  const fromIndex = lanes.findIndex((lane) => lane.id === laneId);
  return fromIndex !== -1 && slot > fromIndex ? slot - 1 : slot;
}

export interface StepLaneParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly direction: LaneDirection;
}

/** Um passo do teclado: troca a coluna de lugar com a vizinha da esquerda ou da direita. */
export function stepLane(params: StepLaneParams): readonly BoardLane[] {
  const { lanes, laneId, direction } = params;
  const fromIndex = lanes.findIndex((lane) => lane.id === laneId);
  if (fromIndex === -1) {
    return lanes;
  }
  return moveLane({
    lanes,
    laneId,
    toIndex: direction === 'left' ? fromIndex - 1 : fromIndex + 1,
  });
}

export interface SetWipLimitParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  readonly limit: number | undefined;
  /** O limite bloqueia a entrada manual; sem limite, não vale. */
  readonly strict?: boolean;
}

/** Define o limite de cards da coluna; `undefined` tira o limite, e um valor que não é inteiro positivo é ignorado. */
export function setWipLimit(params: SetWipLimitParams): readonly BoardLane[] {
  const { lanes, laneId, limit } = params;
  const lane = lanes.find((candidate) => candidate.id === laneId);
  const valid = limit === undefined || (Number.isInteger(limit) && limit > 0);
  const wipStrict = limit !== undefined && params.strict ? true : undefined;
  const unchanged = lane?.wipLimit === limit && lane?.wipStrict === wipStrict;
  if (!lane || !valid || unchanged) {
    return lanes;
  }
  return lanes.map((candidate) =>
    candidate.id === laneId
      ? { ...candidate, wipLimit: limit, wipStrict }
      : candidate,
  );
}

export function isOverLimit(lane: BoardLane): boolean {
  return lane.wipLimit !== undefined && laneCardCount(lane) > lane.wipLimit;
}

/** A coluna bloqueia pelo limite e não tem vaga: recusa a entrada de card movido por pessoa. */
export function isFull(lane: BoardLane): boolean {
  return (
    lane.wipStrict === true &&
    lane.wipLimit !== undefined &&
    laneCardCount(lane) >= lane.wipLimit
  );
}

export interface FullLaneOfParams {
  readonly lanes: readonly BoardLane[];
  readonly laneId: string;
  /** Card que entra; sem ele, é um card novo. O card que já está na coluna não conta como entrada. */
  readonly cardId?: string;
}

/** A coluna de destino, quando ela está cheia e o card vem de fora dela. */
export function fullLaneOf(params: FullLaneOfParams): BoardLane | undefined {
  const target = params.lanes.find((lane) => lane.id === params.laneId);
  if (!target || !isFull(target)) {
    return undefined;
  }
  const inside = target.cards.some((card) => card.id === params.cardId);
  return inside ? undefined : target;
}

export interface LanesBeforeAfter {
  readonly before: readonly BoardLane[];
  readonly after: readonly BoardLane[];
}

/**
 * Coluna cheia que bloqueia e que a mudança fez receber um card de fora, passando do limite; devolve a coluna como
 * era antes. Reordenar dentro da coluna não conta.
 */
export function overfilledLane(
  change: LanesBeforeAfter,
): BoardLane | undefined {
  for (const lane of change.after) {
    if (!lane.wipStrict || lane.wipLimit === undefined) {
      continue;
    }
    if (lane.cards.length <= lane.wipLimit) {
      continue;
    }
    const previous = change.before.find(
      (candidate) => candidate.id === lane.id,
    );
    const previousIds = new Set(previous?.cards.map((card) => card.id));
    const entered = lane.cards.some((card) => !previousIds.has(card.id));
    if (entered) {
      return previous ?? lane;
    }
  }
  return undefined;
}

export interface UsesLimitParams {
  readonly lane: BoardLane;
  /** Coluna de conclusão do quadro, que nunca usa limite. */
  readonly doneLaneId: string | undefined;
}

/** A coluna usa limite de cards: ligou o recurso ou já tem um limite gravado, e não é a de conclusão. */
export function usesLimit({ lane, doneLaneId }: UsesLimitParams): boolean {
  if (lane.id === doneLaneId) {
    return false;
  }
  return lane.wipEnabled === true || lane.wipLimit !== undefined;
}

export interface SetLimitLanesParams {
  readonly lanes: readonly BoardLane[];
  /** Colunas que usam limite; as outras perdem o limite e o bloqueio. */
  readonly laneIds: readonly string[];
  readonly doneLaneId: string | undefined;
}

/** Liga o recurso de limite nas colunas pedidas e o desliga, com o limite e o bloqueio, nas demais e na de conclusão. */
export function setLimitLanes(
  params: SetLimitLanesParams,
): readonly BoardLane[] {
  const { lanes, laneIds, doneLaneId } = params;
  let changed = false;
  const next = lanes.map((lane) => {
    const enabled = laneIds.includes(lane.id) && lane.id !== doneLaneId;
    if (enabled) {
      if (lane.wipEnabled === true || lane.wipLimit !== undefined) {
        return lane;
      }
      changed = true;
      return { ...lane, wipEnabled: true };
    }
    const hasLimit =
      lane.wipEnabled !== undefined ||
      lane.wipLimit !== undefined ||
      lane.wipStrict !== undefined;
    if (!hasLimit) {
      return lane;
    }
    changed = true;
    return {
      ...lane,
      wipEnabled: undefined,
      wipLimit: undefined,
      wipStrict: undefined,
    };
  });
  return changed ? next : lanes;
}
