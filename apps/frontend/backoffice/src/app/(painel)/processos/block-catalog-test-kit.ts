import type { NodeType } from '@/shared/api/process-contract';

import { type BlockCatalog, specsOfNodeTypes } from './block-catalog';
import { BLOCK_SPECS } from './model/block-specs';
import type { BlockKind, BlockSpec, InputLimit } from './model/blocks';
import type { EventCapability } from './model/declarations';

const INPUT_LIMITS: Readonly<Record<InputLimit, number | null>> = {
  none: 0,
  one: 1,
  many: null,
};

type EventMembers = Pick<NodeType, 'fields' | 'eventDefinitionTypes'>;

const NO_EVENTS: EventMembers = { fields: [], eventDefinitionTypes: [] };

/** Os eventos de cada nó, iguais aos do golden do serviço (`apps/backend/process/src/test/resources/node-types.json`). */
const EVENTS_BY_KIND: Readonly<Partial<Record<BlockKind, EventMembers>>> = {
  end: {
    fields: [{ name: 'eventInputs', type: 'event-inputs', required: false }],
    eventDefinitionTypes: [
      'error',
      'escalation',
      'signal',
      'message',
      'terminate',
    ],
  },
  'throw-event': {
    fields: [{ name: 'eventInputs', type: 'event-inputs', required: false }],
    eventDefinitionTypes: ['escalation', 'signal', 'message'],
  },
  exception: {
    fields: [{ name: 'eventOutputs', type: 'event-outputs', required: false }],
    eventDefinitionTypes: ['error', 'escalation', 'signal', 'message', 'timer'],
  },
  'wait-event': {
    fields: [{ name: 'eventOutputs', type: 'event-outputs', required: false }],
    eventDefinitionTypes: ['signal', 'message', 'timer'],
  },
  timer: { fields: [], eventDefinitionTypes: ['timer'] },
  start: {
    fields: [{ name: 'eventOutputs', type: 'event-outputs', required: false }],
    eventDefinitionTypes: ['signal', 'message', 'timer'],
  },
};

function outputLimitOf({ output, outputLimit }: BlockSpec): number | null {
  if (output === 'none') {
    return 0;
  }
  return outputLimit === 'many' ? null : 1;
}

/** O catálogo de nós que o serviço devolve, com os mesmos tipos e limites que o painel conhece e os eventos de cada um. */
export function panelNodeTypes(): NodeType[] {
  return BLOCK_SPECS.map((spec) => ({
    kind: spec.kind,
    inputLimit: INPUT_LIMITS[spec.input],
    outputMode: spec.output,
    outputLimit: outputLimitOf(spec),
    ports: [],
    ...(EVENTS_BY_KIND[spec.kind] ?? NO_EVENTS),
  }));
}

/** O catálogo como o editor o recebe depois de ler o serviço. */
export const SERVICE_BLOCK_CATALOG: BlockCatalog = {
  kind: 'ready',
  specs: specsOfNodeTypes(panelNodeTypes()),
};

/** O que o serviço aceita como evento no bloco. */
export function serviceEventOf(kind: BlockKind): EventCapability | undefined {
  return specsOfNodeTypes(panelNodeTypes()).find((spec) => spec.kind === kind)
    ?.event;
}
