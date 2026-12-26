import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import type { DataMapping, EventInput, EventOutput } from './blocks';
import type {
  EventDefinition,
  EventDefinitionType,
  TerminateEventDefinition,
  TimerEventDefinition,
} from './declarations';
import {
  compact,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';
import { EVENT_DEFINITION_TYPES } from './event-types';

function isDefinitionType(value: unknown): value is EventDefinitionType {
  return (EVENT_DEFINITION_TYPES as readonly unknown[]).includes(value);
}

/** A definição de tempo com os tempos como estão: quantos vêm e o que cada um diz é a validação que confere. */
function readTimerDefinition(
  record: UnknownRecord,
  tally: Tally,
): TimerEventDefinition | null {
  const base = readBase(record, tally);
  if (base === null) {
    return null;
  }
  const time = (member: string) =>
    optional({ record, member, isValid: isText, tally });
  return compact({
    ...base,
    type: 'timer' as const,
    timeDate: time('timeDate'),
    timeDuration: time('timeDuration'),
    timeCycle: time('timeCycle'),
    timeZone: time('timeZone'),
  });
}

/** O término só tem o que todo elemento tem: o `process` recusa qualquer membro a mais. */
function readTerminateDefinition(
  record: UnknownRecord,
  tally: Tally,
): TerminateEventDefinition | null {
  const base = readBase(record, tally);
  return base === null ? null : { ...base, type: 'terminate' };
}

/** Uma definição de evento; o tipo que o motor não executa não se lê. */
export function readDefinition(
  value: unknown,
  tally: Tally,
): EventDefinition | null {
  if (isRecord(value) && value.type === 'timer') {
    return readTimerDefinition(value, tally);
  }
  if (isRecord(value) && value.type === 'terminate') {
    return readTerminateDefinition(value, tally);
  }
  if (!isRecord(value) || !isDefinitionType(value.type)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  const record = value;
  const member = `${value.type}Ref` as const;
  const operation =
    value.type === 'message'
      ? {
          operationRef: optional({
            record,
            member: 'operationRef',
            isValid: isText,
            tally,
          }),
        }
      : {};
  return compact({
    ...base,
    type: value.type,
    [member]: optional({ record, member, isValid: isText, tally }),
    ...operation,
  }) as EventDefinition;
}

/** O que dá para ler dos campos de definição de um bloco e se algo saiu. */
export interface EventRead<T> {
  readonly value: readonly T[] | undefined;
  readonly adjusted: boolean;
}

function readEvent<T>(
  value: unknown,
  read: (item: unknown, tally: Tally) => T | null,
): EventRead<T> {
  if (value === undefined) {
    return { value: undefined, adjusted: false };
  }
  const tally: Tally = { count: 0 };
  const items = readList({ value, read, tally });
  return {
    value: items.length === 0 ? undefined : items,
    adjusted: tally.count > 0,
  };
}

export function readEventDefinitions(
  value: unknown,
): EventRead<EventDefinition> {
  return readEvent(value, readDefinition);
}

export function readDefinitionRefs(value: unknown): EventRead<string> {
  return readEvent(value, (item) =>
    isText(item) && item !== '' ? item : null,
  );
}

function readMapping(value: unknown): DataMapping | null {
  if (!isRecord(value) || !isText(value.id) || !isText(value.key)) {
    return null;
  }
  if (!isText(value.expression)) {
    return null;
  }
  return { id: value.id, key: value.key, expression: value.expression };
}

function readInput(value: unknown, tally: Tally): EventInput | null {
  if (!isRecord(value) || !isText(value.definitionId)) {
    return null;
  }
  const mappings = readList({
    value: value.mappings,
    read: readMapping,
    tally,
  });
  return { definitionId: value.definitionId, mappings };
}

export function readEventInputs(value: unknown): EventRead<EventInput> {
  return readEvent(value, readInput);
}

function readOutput(value: unknown): EventOutput | null {
  if (!isRecord(value) || !isText(value.definitionId) || !isText(value.key)) {
    return null;
  }
  return { definitionId: value.definitionId, key: value.key };
}

export function readEventOutputs(value: unknown): EventRead<EventOutput> {
  return readEvent(value, readOutput);
}
