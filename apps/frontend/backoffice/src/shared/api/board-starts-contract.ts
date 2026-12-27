/** Os Inícios por evento que os vínculos de um quadro inscreveram, como o `run` os devolve. */
import {
  isStartEventKind,
  type StartEventKind,
} from '@/shared/process/start-text';
import {
  isFilledText,
  isRecord,
  optionalText,
} from '@/shared/process/stored-values';

export interface LastOccurrence {
  readonly occurredAt: string;
  /** O código da recusa; ausente quando a ocorrência pediu o cartão ao quadro. */
  readonly refusal?: string;
}

export interface SubscribedStart {
  readonly nodeId: string;
  readonly name: string;
  readonly kind: StartEventKind;
  /** O fuso da definição, só no tempo. */
  readonly timeZone?: string;
  /** O próximo disparo do tempo; ausente quando não há outro. */
  readonly nextAt?: string;
  /** Por que o Início não dispara. */
  readonly problem?: string;
  readonly lastOccurrence?: LastOccurrence;
}

export interface BindingStarts {
  readonly bindingKey: string;
  readonly bindingVersion: number;
  readonly starts: readonly SubscribedStart[];
}

function toLastOccurrence(value: unknown): LastOccurrence | undefined {
  if (!isRecord(value) || !isFilledText(value.occurredAt)) {
    return undefined;
  }
  const refusal = optionalText(value.refusal);
  return {
    occurredAt: value.occurredAt,
    ...(refusal !== undefined && { refusal }),
  };
}

function toSubscribedStart(value: unknown): SubscribedStart | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.nodeId) ||
    !isStartEventKind(value.kind)
  ) {
    return null;
  }
  const timeZone = optionalText(value.timeZone);
  const nextAt = optionalText(value.nextAt);
  const problem = optionalText(value.problem);
  const lastOccurrence = toLastOccurrence(value.lastOccurrence);
  return {
    nodeId: value.nodeId,
    name: optionalText(value.name) ?? value.nodeId,
    kind: value.kind,
    ...(timeZone !== undefined && { timeZone }),
    ...(nextAt !== undefined && { nextAt }),
    ...(problem !== undefined && { problem }),
    ...(lastOccurrence !== undefined && { lastOccurrence }),
  };
}

function toBindingStarts(value: unknown): BindingStarts | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.bindingKey) ||
    typeof value.bindingVersion !== 'number' ||
    !Array.isArray(value.starts)
  ) {
    return null;
  }
  const starts = value.starts.map(toSubscribedStart);
  if (!starts.every((start) => start !== null)) {
    return null;
  }
  return {
    bindingKey: value.bindingKey,
    bindingVersion: value.bindingVersion,
    starts,
  };
}

/** Lê os Inícios inscritos do quadro; `null` quando algum sai do formato. */
export function toBoardStarts(value: unknown): readonly BindingStarts[] | null {
  if (!isRecord(value) || !Array.isArray(value.items)) {
    return null;
  }
  const items = value.items.map(toBindingStarts);
  return items.every((item) => item !== null) ? items : null;
}
