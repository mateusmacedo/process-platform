import type { NodeType } from '@/shared/api/process-contract';
import { BLOCK_SPECS } from './model/block-specs';
import type { BlockSpec, InputLimit, OutputMode } from './model/blocks';
import type {
  EventCapability,
  EventRole,
  EventTriggerType,
} from './model/declarations';
import { EVENT_TRIGGER_TYPES } from './model/event-types';

/** Os blocos que a biblioteca oferece: lidos do serviço, com a leitura em andamento ou falha. */
export type BlockCatalog =
  | { readonly kind: 'loading' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly retry: () => void;
    }
  | { readonly kind: 'ready'; readonly specs: readonly BlockSpec[] };

/** Os blocos como o painel os conhece, para o editor montado sem o serviço (nos testes de componente). */
export const LOCAL_BLOCK_CATALOG: BlockCatalog = {
  kind: 'ready',
  specs: BLOCK_SPECS,
};

const OUTPUT_MODES: readonly OutputMode[] = [
  'none',
  'single',
  'branches',
  'events',
  'verdicts',
  'passes',
];

function inputOf(limit: number | null): InputLimit {
  if (limit === 0) {
    return 'none';
  }
  return limit === 1 ? 'one' : 'many';
}

function outputOf(mode: string, fallback: OutputMode): OutputMode {
  return OUTPUT_MODES.find((known) => known === mode) ?? fallback;
}

/** O limite da saída que o serviço diz; o serviço que não o traz fica com o do painel. */
function outputLimitOf(
  limit: number | null | undefined,
  { outputLimit }: BlockSpec,
): Pick<BlockSpec, 'outputLimit'> {
  if (limit === undefined) {
    return { outputLimit };
  }
  return { outputLimit: limit === null ? 'many' : undefined };
}

interface EventRoleParams {
  readonly type: NodeType;
  readonly types: readonly EventTriggerType[];
}

/**
 * WHY: o catálogo não tem um campo com o sentido do evento, mas diz os dados que cada nó aceita: só quem lança tem
 * `eventInputs` (os dados lançados), e só quem captura tem `eventOutputs` (os dados capturados). O tempo não traz dado,
 * e o bloco que só espera por ele captura sem ter o campo.
 */
function eventRoleOf({ type, types }: EventRoleParams): EventRole | undefined {
  const names = new Set(type.fields.map((field) => field.name));
  if (names.has('eventInputs')) {
    return 'throw';
  }
  const onlyTimer = types.every((known) => known === 'timer');
  return names.has('eventOutputs') || onlyTimer ? 'catch' : undefined;
}

/** O que o nó lança ou captura, com os tipos que o painel conhece, na ordem em que a tela os oferece. */
function eventOf(type: NodeType): EventCapability | undefined {
  const types = EVENT_TRIGGER_TYPES.filter((known) =>
    type.eventDefinitionTypes.includes(known),
  );
  const role = eventRoleOf({ type, types });
  return role === undefined || types.length === 0 ? undefined : { role, types };
}

/**
 * Os blocos que a biblioteca oferece: os tipos do serviço que o painel sabe desenhar, na ordem da biblioteca, com
 * rótulo, dica e categoria do painel e, do serviço, os limites de entrada, o modo de saída e os eventos que o bloco
 * lança ou captura. Tipo que o serviço não tem não é oferecido, e tipo que o painel não conhece não tem como ser
 * mostrado.
 */
export function specsOfNodeTypes(types: readonly NodeType[]): BlockSpec[] {
  const byKind = new Map(types.map((type) => [type.kind, type]));
  const specs: BlockSpec[] = [];
  for (const spec of BLOCK_SPECS) {
    const type = byKind.get(spec.kind);
    if (type !== undefined) {
      specs.push({
        ...spec,
        input: inputOf(type.inputLimit),
        output: outputOf(type.outputMode, spec.output),
        ...outputLimitOf(type.outputLimit, spec),
        event: eventOf(type),
      });
    }
  }
  return specs;
}
