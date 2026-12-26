/** Por onde um processo começa, lido do desenho gravado: os Inícios do canvas principal e os eventos de cada um. */
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import type { StartTimer } from './next-start';
import { isStartEventKind, type StartEventKind } from './start-text';
import {
  isFilledText,
  isRecord,
  optionalText,
  type UnknownRecord,
} from './stored-values';

/** Um evento que começa o processo sozinho. */
export interface StartEvent {
  readonly definitionId: string;
  readonly kind: StartEventKind;
  /** O nome da mensagem ou do sinal; ausente no tempo e quando o desenho ainda não o escolheu. */
  readonly eventName?: string;
  /** Só no tempo. */
  readonly timer?: StartTimer;
}

export interface ProcessStart {
  readonly nodeId: string;
  readonly name: string;
  /** Vazio no Início sem gatilho, por onde uma pessoa ou a coluna começa. */
  readonly events: readonly StartEvent[];
}

const UNNAMED_START = 'Início sem título';

function recordsOf(value: unknown): readonly UnknownRecord[] {
  return Array.isArray(value) ? value.filter(isRecord) : [];
}

interface EventParams {
  readonly definition: UnknownRecord;
  readonly declarations: UnknownRecord;
}

/** O nome declarado na raiz que a definição referencia. */
function eventNameOf({
  definition,
  declarations,
}: EventParams): string | undefined {
  const signal = definition.type === 'signal';
  const ref = signal ? definition.signalRef : definition.messageRef;
  const declared = recordsOf(
    signal ? declarations.signals : declarations.messages,
  ).find((declaration) => declaration.id === ref);
  return isFilledText(declared?.name) ? declared.name : undefined;
}

function timerOf(definition: UnknownRecord): StartTimer {
  return {
    timeDate: optionalText(definition.timeDate),
    timeCycle: optionalText(definition.timeCycle),
    timeZone: optionalText(definition.timeZone),
  };
}

function eventOf(params: EventParams): StartEvent | null {
  const { id, type } = params.definition;
  if (!isFilledText(id) || !isStartEventKind(type)) {
    return null;
  }
  if (type === 'timer') {
    return { definitionId: id, kind: type, timer: timerOf(params.definition) };
  }
  const eventName = eventNameOf(params);
  return {
    definitionId: id,
    kind: type,
    ...(eventName !== undefined && { eventName }),
  };
}

interface StartParams {
  readonly node: UnknownRecord;
  readonly declarations: UnknownRecord;
}

/** As definições do bloco: as escritas nele e as reutilizáveis que ele cita. */
function definitionsOf({
  node,
  declarations,
}: StartParams): readonly UnknownRecord[] {
  const data = isRecord(node.data) ? node.data : {};
  const refs = Array.isArray(data.eventDefinitionRefs)
    ? data.eventDefinitionRefs
    : [];
  const reusable = recordsOf(declarations.eventDefinitions);
  return [
    ...recordsOf(data.eventDefinitions),
    ...refs.flatMap((ref) => reusable.filter(({ id }) => id === ref)),
  ];
}

function startOf(params: StartParams): ProcessStart | null {
  const { node, declarations } = params;
  if (node.type !== 'start' || !isFilledText(node.id)) {
    return null;
  }
  const label = isRecord(node.data) ? node.data.label : undefined;
  return {
    nodeId: node.id,
    name: isFilledText(label) ? label.trim() : UNNAMED_START,
    events: definitionsOf(params)
      .map((definition) => eventOf({ definition, declarations }))
      .filter((event) => event !== null),
  };
}

/** Os Inícios do canvas principal, na ordem do desenho; o de um subprocesso não começa o processo. */
export function processStarts(
  document: ProcessDocumentPayload,
): readonly ProcessStart[] {
  const graph = isRecord(document.graph) ? document.graph : {};
  const declarations = isRecord(document.declarations)
    ? document.declarations
    : {};
  return recordsOf(graph.nodes)
    .map((node) => startOf({ node, declarations }))
    .filter((start) => start !== null);
}

/** Os Inícios por onde uma pessoa, a coluna ou uma chamada pode começar. */
export function plainStarts(
  starts: readonly ProcessStart[],
): readonly ProcessStart[] {
  return starts.filter(({ events }) => events.length === 0);
}

/** Os Inícios que um evento dispara. */
export function eventStarts(
  starts: readonly ProcessStart[],
): readonly ProcessStart[] {
  return starts.filter(({ events }) => events.length > 0);
}
