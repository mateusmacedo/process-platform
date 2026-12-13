import { refuseConflict } from './handler';
import type {
  BindingRecord,
  BoardRecord,
  CapacityWaitRecord,
  CardRecord,
} from './records';
import type { BoardWorld } from './world';

/** O prazo padrão da espera por vaga no `board` (ADR 0042). */
const WAIT_TIMEOUT_MS = 24 * 60 * 60 * 1000;

let arrivals = 0;

function nextArrival(): number {
  arrivals += 1;
  return arrivals;
}

function deadlineFrom(at: Date): string {
  return new Date(at.getTime() + WAIT_TIMEOUT_MS).toISOString();
}

function arrivalOf(card: CardRecord): number {
  return card.capacityWait?.arrival ?? 0;
}

interface ColumnAt {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly columnId: string;
}

function hasColumn({ board, columnId }: ColumnAt): boolean {
  return board.columns.some((column) => column.id === columnId);
}

/** A coluna tem limite rígido e nenhuma vaga para mais um card. */
function isFull({ world, board, columnId }: ColumnAt): boolean {
  const column = board.columns.find((candidate) => candidate.id === columnId);
  if (column?.wip?.strict !== true) {
    return false;
  }
  const occupants = world.columnCards({ board, columnId });
  return occupants.length >= column.wip.limit;
}

/** As esperas abertas na fila da coluna, da mais antiga para a mais nova. */
function queueOf({ world, board, columnId }: ColumnAt): CardRecord[] {
  const waiting = world.cards.filter(
    (card) =>
      card.boardId === board.id &&
      card.archived === null &&
      card.capacityWait?.state === 'waiting' &&
      card.capacityWait.columnId === columnId,
  );
  return waiting.sort((left, right) => arrivalOf(left) - arrivalOf(right));
}

export interface WaitDecision extends ColumnAt {
  /** O vínculo fixado na reserva do card, que diz o que fazer com a coluna cheia. */
  readonly binding: BindingRecord;
}

/**
 * Se o marco espera a vaga em vez de mover: o vínculo pede espera e a coluna está cheia pelo limite rígido, ou já tem
 * espera na fila, para o pedido novo não passar na frente das antigas.
 */
export function waitsForSlot(decision: WaitDecision): boolean {
  if (decision.binding.onAutomatedMoveAtCapacity !== 'wait') {
    return false;
  }
  return isFull(decision) || queueOf(decision).length > 0;
}

export interface WaitStart {
  readonly world: BoardWorld;
  readonly card: CardRecord;
  readonly columnId: string;
  readonly milestone: string;
  readonly runId: string;
}

/** O card passa a esperar vaga no fim da fila da coluna, com o prazo padrão (`card.capacity-wait-started.v1`). */
export function startCapacityWait(start: WaitStart): CardRecord {
  const { world, card, columnId, milestone, runId } = start;
  const now = new Date();
  const wait: CapacityWaitRecord = {
    columnId,
    milestone,
    runId,
    since: now.toISOString(),
    deadline: deadlineFrom(now),
    state: 'waiting',
    arrival: nextArrival(),
  };
  world.recordActivity({
    card,
    type: 'card.capacity-wait-started.v1',
    body: { runId, milestone, columnId, deadline: wait.deadline },
  });
  return world.saveCard({
    ...card,
    capacityWait: wait,
    revision: card.revision + 1,
  });
}

export interface WaitEnding {
  readonly world: BoardWorld;
  readonly card: CardRecord;
  /** `admitted`, `run_closed` ou o código da recusa. */
  readonly outcome: string;
}

/** Registra o fim da espera com o desfecho (`card.capacity-wait-ended.v1`); quem chama grava o card sem ela. */
export function recordWaitEnded({ world, card, outcome }: WaitEnding): void {
  const wait = card.capacityWait;
  if (wait === null) {
    return;
  }
  world.recordActivity({
    card,
    type: 'card.capacity-wait-ended.v1',
    body: {
      runId: wait.runId,
      milestone: wait.milestone,
      columnId: wait.columnId,
      outcome,
    },
  });
}

/**
 * A espera que a vaga aberta admite agora: a da frente de uma fila cuja coluna tem vaga, a mais antiga entre as
 * colunas; `undefined` sem nenhuma.
 */
export function nextAdmissible(world: BoardWorld): CardRecord | undefined {
  const waiting = world.cards.filter(
    (card) => card.archived === null && card.capacityWait?.state === 'waiting',
  );
  waiting.sort((left, right) => arrivalOf(left) - arrivalOf(right));
  for (const card of waiting) {
    const board = world.boardOf(card);
    const columnId = card.capacityWait?.columnId ?? '';
    const at = { world, board, columnId };
    const front = queueOf(at)[0];
    if (front?.id === card.id && hasColumn(at) && !isFull(at)) {
      return card;
    }
  }
  return undefined;
}

export interface WaitRetry {
  readonly world: BoardWorld;
  readonly card: CardRecord;
}

/**
 * A nova tentativa da espera vencida (`card.capacity-wait-retried.v1`): ela volta ao fim da fila, com prazo novo; sem
 * espera vencida, `409 capacity_wait_not_expired`, como o `board`.
 */
export function retryCapacityWait({ world, card }: WaitRetry): CardRecord {
  const wait = card.capacityWait;
  if (wait?.state !== 'expired') {
    refuseConflict({
      code: 'capacity_wait_not_expired',
      message: `O cartão ${card.title} não tem espera por vaga vencida para tentar de novo.`,
    });
  }
  const now = new Date();
  const retried: CapacityWaitRecord = {
    ...wait,
    since: now.toISOString(),
    deadline: deadlineFrom(now),
    state: 'waiting',
    arrival: nextArrival(),
  };
  world.recordActivity({
    card,
    type: 'card.capacity-wait-retried.v1',
    body: {
      runId: wait.runId,
      milestone: wait.milestone,
      columnId: wait.columnId,
      deadline: retried.deadline,
    },
  });
  return world.saveCard({
    ...card,
    capacityWait: retried,
    revision: card.revision + 1,
  });
}

export interface WaitOfCard {
  readonly world: BoardWorld;
  readonly cardId: string;
}

/**
 * O prazo da espera do card venceu sem vaga, como o reconciliador do `board` marca (`card.capacity-wait-expired.v1`):
 * ela sai da fila, o card mostra a falha, e o processo continua esperando o marco.
 */
export function expireCapacityWait({ world, cardId }: WaitOfCard): CardRecord {
  const card = world.cards.find((candidate) => candidate.id === cardId);
  const wait = card?.capacityWait;
  if (card === undefined || wait?.state !== 'waiting') {
    throw new Error(`O card ${cardId} não espera vaga para o prazo vencer.`);
  }
  world.recordActivity({
    card,
    type: 'card.capacity-wait-expired.v1',
    body: {
      runId: wait.runId,
      milestone: wait.milestone,
      columnId: wait.columnId,
    },
  });
  return world.saveCard({
    ...card,
    capacityWait: { ...wait, state: 'expired' },
    revision: card.revision + 1,
  });
}
