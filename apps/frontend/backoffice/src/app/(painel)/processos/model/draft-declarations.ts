import { isRecord } from '@/shared/process/stored-values';

import type { Declarations } from './declarations';
import { readContract, readEndPoint } from './draft-contracts';
import {
  readCorrelationKey,
  readCorrelationProperty,
  readCorrelationSubscription,
} from './draft-correlation';
import { readError } from './draft-errors';
import { readEscalation } from './draft-escalations';
import { readDefinition } from './draft-event-definitions';
import { readInterface, readRef } from './draft-interfaces';
import { readItem } from './draft-items';
import { readList, type Tally } from './draft-members';
import { readMessage } from './draft-messages';
import { readSignal } from './draft-signals';

/** As definições do processo lidas de um rascunho; `undefined` quando o documento não as traz. */
export function readDeclarations(
  value: unknown,
  tally: Tally,
): Declarations | undefined {
  if (value === undefined) {
    return undefined;
  }
  if (!isRecord(value)) {
    tally.count += 1;
    return undefined;
  }
  return {
    itemDefinitions: readList({
      value: value.itemDefinitions,
      read: readItem,
      tally,
    }),
    errors: readList({ value: value.errors, read: readError, tally }),
    escalations: readList({
      value: value.escalations,
      read: readEscalation,
      tally,
    }),
    signals: readList({ value: value.signals, read: readSignal, tally }),
    messages: readList({ value: value.messages, read: readMessage, tally }),
    correlationProperties: readList({
      value: value.correlationProperties,
      read: readCorrelationProperty,
      tally,
    }),
    correlationKeys: readList({
      value: value.correlationKeys,
      read: readCorrelationKey,
      tally,
    }),
    correlationSubscriptions: readList({
      value: value.correlationSubscriptions,
      read: readCorrelationSubscription,
      tally,
    }),
    eventDefinitions: readList({
      value: value.eventDefinitions,
      read: readDefinition,
      tally,
    }),
    interfaces: readList({
      value: value.interfaces,
      read: readInterface,
      tally,
    }),
    supportedInterfaceRefs: readList({
      value: value.supportedInterfaceRefs,
      read: readRef,
      tally,
    }),
    endPoints: readList({
      value: value.endPoints,
      read: readEndPoint,
      tally,
    }),
    serviceContracts: readList({
      value: value.serviceContracts,
      read: readContract,
      tally,
    }),
  };
}
