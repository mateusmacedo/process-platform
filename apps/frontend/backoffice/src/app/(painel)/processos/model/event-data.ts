/**
 * Os campos de definição de evento de um bloco: as definições contidas e referidas, a carga lançada por um evento
 * e os dados capturados por uma borda ou uma espera. Toda mudança devolve o pedaço dos dados do bloco a gravar, com a carga e a
 * captura na ordem das definições, como o `process` exige.
 */

import { suggestDataKey, uniqueDataKey } from '@/shared/process/data-keys';
import type { BlockData, DataMapping, EventInput, EventOutput } from './blocks';
import {
  type Declarations,
  definitionsOf,
  type EventCarrier,
  type EventDefinition,
  type EventRole,
} from './declarations';
import {
  declarationOf,
  structureOf,
  triggerWords,
  withDefinitionRef,
} from './event-types';

export type EventPatch = Partial<
  Pick<
    BlockData,
    | 'eventDefinitions'
    | 'eventDefinitionRefs'
    | 'eventInputs'
    | 'eventOutputs'
    | 'interrupting'
    | 'deadline'
  >
>;

interface Keyed {
  readonly definitionId: string;
}

interface OrderParams<T> {
  readonly entries: readonly T[] | undefined;
  readonly ids: readonly string[];
}

/** As entradas das definições que ficaram, na ordem delas; sem nenhuma, o campo sai. */
function orderedBy<T extends Keyed>(params: OrderParams<T>): T[] | undefined {
  const { entries = [], ids } = params;
  const ordered: T[] = [];
  for (const id of ids) {
    const found = entries.find((entry) => entry.definitionId === id);
    if (found !== undefined) {
      ordered.push(found);
    }
  }
  return ordered.length === 0 ? undefined : ordered;
}

function listOrNone<T>(items: readonly T[]): readonly T[] | undefined {
  return items.length === 0 ? undefined : items;
}

interface DefinedParams {
  readonly data: EventCarrier & Pick<BlockData, 'eventInputs' | 'eventOutputs'>;
  readonly declarations: Declarations;
}

/** A carga e a captura acertadas com as definições do bloco. */
function alignedPatch({ data, declarations }: DefinedParams): EventPatch {
  const ids = definitionsOf(data, declarations).map(
    (definition) => definition.id,
  );
  return {
    eventDefinitions: listOrNone(data.eventDefinitions ?? []),
    eventDefinitionRefs: listOrNone(data.eventDefinitionRefs ?? []),
    eventInputs: orderedBy({ entries: data.eventInputs, ids }),
    eventOutputs: orderedBy({ entries: data.eventOutputs, ids }),
  };
}

interface ChangeParams extends DefinedParams {
  readonly change: (carrier: EventCarrier) => EventCarrier;
}

/** O pedaço a gravar depois de mudar as definições, com a carga e a captura já acertadas. */
export function changedPatch({
  data,
  declarations,
  change,
}: ChangeParams): EventPatch {
  return alignedPatch({ data: { ...data, ...change(data) }, declarations });
}

export interface AddDefinitionParams extends DefinedParams {
  readonly definition: EventDefinition;
}

export function addDefinition(params: AddDefinitionParams): EventPatch {
  const { definition } = params;
  return changedPatch({
    ...params,
    change: (carrier) => ({
      eventDefinitions: [...(carrier.eventDefinitions ?? []), definition],
    }),
  });
}

export interface ReferenceParams extends DefinedParams {
  readonly definitionId: string;
}

/** Passa a usar uma definição reutilizável do processo. */
export function addReference(params: ReferenceParams): EventPatch {
  const { definitionId } = params;
  return changedPatch({
    ...params,
    change: (carrier) => ({
      eventDefinitionRefs: [
        ...(carrier.eventDefinitionRefs ?? []),
        definitionId,
      ],
    }),
  });
}

/** Tira a definição, contida ou referida, com a carga e a captura dela. */
export function removeDefinition(params: ReferenceParams): EventPatch {
  const { definitionId } = params;
  return changedPatch({
    ...params,
    change: (carrier) => ({
      eventDefinitions: (carrier.eventDefinitions ?? []).filter(
        (definition) => definition.id !== definitionId,
      ),
      eventDefinitionRefs: (carrier.eventDefinitionRefs ?? []).filter(
        (ref) => ref !== definitionId,
      ),
    }),
  });
}

interface MoveListParams<T> {
  readonly items: readonly T[];
  readonly index: number;
  readonly offset: -1 | 1;
}

function moved<T>({ items, index, offset }: MoveListParams<T>): readonly T[] {
  const target = index + offset;
  const item = items[index];
  if (item === undefined || target < 0 || target >= items.length) {
    return items;
  }
  const rest = items.filter((_, position) => position !== index);
  return [...rest.slice(0, target), item, ...rest.slice(target)];
}

export interface MoveDefinitionParams extends ReferenceParams {
  /** -1 sobe na ordem, 1 desce. */
  readonly offset: -1 | 1;
}

/** Muda a definição de lugar na lista em que ela está, contidas ou referidas. */
export function moveDefinition(params: MoveDefinitionParams): EventPatch {
  const { definitionId, offset } = params;
  return changedPatch({
    ...params,
    change: (carrier) => {
      const contained = carrier.eventDefinitions ?? [];
      const refs = carrier.eventDefinitionRefs ?? [];
      return {
        eventDefinitions: moved({
          items: contained,
          index: contained.findIndex((item) => item.id === definitionId),
          offset,
        }),
        eventDefinitionRefs: moved({
          items: refs,
          index: refs.indexOf(definitionId),
          offset,
        }),
      };
    },
  });
}

export interface ChooseDeclarationParams extends ReferenceParams {
  /** Sem declaração, a definição vale para qualquer uma do tipo. */
  readonly ref: string | undefined;
}

export function chooseDeclaration(params: ChooseDeclarationParams): EventPatch {
  const { definitionId, ref } = params;
  return changedPatch({
    ...params,
    change: (carrier) => ({
      eventDefinitions: (carrier.eventDefinitions ?? []).map((definition) =>
        definition.id === definitionId
          ? withDefinitionRef(definition, ref)
          : definition,
      ),
    }),
  });
}

interface ReplaceEntryParams<T> {
  readonly entries: readonly T[];
  readonly definitionId: string;
  readonly entry: T | undefined;
}

function replaced<T extends Keyed>(params: ReplaceEntryParams<T>): T[] {
  const { entries, definitionId, entry } = params;
  const others = entries.filter((item) => item.definitionId !== definitionId);
  return entry === undefined ? others : [...others, entry];
}

export interface OutputKeyParams extends ReferenceParams {
  /** Vazia, os dados dessa definição deixam de ser capturados. */
  readonly key: string;
}

export function setOutputKey(params: OutputKeyParams): EventPatch {
  const { data, definitionId, key } = params;
  const entry: EventOutput | undefined =
    key === '' ? undefined : { definitionId, key };
  const entries = replaced({
    ...params,
    entries: data.eventOutputs ?? [],
    entry,
  });
  return alignedPatch({
    ...params,
    data: { ...data, eventOutputs: entries },
  });
}

export interface PayloadParams extends ReferenceParams {
  /** O nome do campo na estrutura da carga. */
  readonly property: string;
  /** Vazia, o campo fica sem preencher. */
  readonly expression: string;
  readonly createId: () => string;
}

interface MappingsParams {
  readonly input: EventInput | undefined;
  readonly params: PayloadParams;
}

function mappingsWith({ input, params }: MappingsParams): DataMapping[] {
  const { property, expression, createId } = params;
  const mappings = [...(input?.mappings ?? [])];
  const index = mappings.findIndex((mapping) => mapping.key === property);
  const current = mappings[index];
  if (expression === '') {
    return mappings.filter((_, position) => position !== index);
  }
  if (current === undefined) {
    return [...mappings, { id: createId(), key: property, expression }];
  }
  mappings[index] = { ...current, expression };
  return mappings;
}

function inputWith(
  params: PayloadParams,
  mappings: readonly DataMapping[],
): EventPatch {
  const { data, definitionId, declarations } = params;
  const several = definitionsOf(data, declarations).length > 1;
  const entry: EventInput | undefined =
    mappings.length === 0 && !several ? undefined : { definitionId, mappings };
  const entries = replaced({
    ...params,
    entries: data.eventInputs ?? [],
    entry,
  });
  return alignedPatch({ ...params, data: { ...data, eventInputs: entries } });
}

export function setPayload(params: PayloadParams): EventPatch {
  const { data, definitionId } = params;
  const input = data.eventInputs?.find(
    (item) => item.definitionId === definitionId,
  );
  return inputWith(params, mappingsWith({ input, params }));
}

export interface RemoveMappingParams extends ReferenceParams {
  readonly mappingId: string;
}

/** Tira uma expressão da carga, como a de um campo que saiu da estrutura. */
export function removeMapping(params: RemoveMappingParams): EventPatch {
  const { data, definitionId, mappingId } = params;
  const entries = (data.eventInputs ?? []).map((input) =>
    input.definitionId === definitionId
      ? {
          ...input,
          mappings: input.mappings.filter(
            (mapping) => mapping.id !== mappingId,
          ),
        }
      : input,
  );
  return alignedPatch({ ...params, data: { ...data, eventInputs: entries } });
}

export interface EntryNeedParams {
  readonly data: EventCarrier;
  readonly definition: EventDefinition;
  readonly declarations: Declarations;
}

/**
 * A definição precisa de entrada própria de dados: a que leva estrutura ou, com mais de uma e alguma estruturada,
 * todas.
 */
export function needsDataEntry(params: EntryNeedParams): boolean {
  const { data, definition, declarations } = params;
  if (structureOf(definition, declarations) !== undefined) {
    return true;
  }
  const definitions = definitionsOf(data, declarations);
  return (
    definitions.length > 1 &&
    definitions.some((other) => structureOf(other, declarations) !== undefined)
  );
}

export interface RequiredEntriesParams extends DefinedParams {
  /** O evento de lançamento leva a carga; a borda e a espera capturam os dados. */
  readonly role: EventRole;
  /** As chaves de dados já em uso no canvas, que a captura nova não pode repetir. */
  readonly takenKeys: ReadonlySet<string>;
}

interface EntryParams extends RequiredEntriesParams {
  readonly definitions: readonly EventDefinition[];
}

function missingInputs({ data, definitions }: EntryParams): EventInput[] {
  const present = new Set(
    (data.eventInputs ?? []).map((input) => input.definitionId),
  );
  return definitions
    .filter((definition) => !present.has(definition.id))
    .map((definition) => ({ definitionId: definition.id, mappings: [] }));
}

function suggestedOutputs(params: EntryParams): EventOutput[] {
  const { data, declarations, definitions, takenKeys } = params;
  const present = new Set(
    (data.eventOutputs ?? []).map((output) => output.definitionId),
  );
  const taken = new Set(takenKeys);
  const outputs: EventOutput[] = [];
  for (const definition of definitions) {
    if (present.has(definition.id)) {
      continue;
    }
    const name = declarationOf(definition, declarations)?.name ?? '';
    const fallback = triggerWords(definition.type).baseName;
    const base = suggestDataKey(name.trim() === '' ? fallback : name);
    const key = uniqueDataKey({ base, taken });
    taken.add(key);
    outputs.push({ definitionId: definition.id, key });
  }
  return outputs;
}

/**
 * A carga vazia do lançamento e a chave sugerida da captura para as definições que precisam de dados, pedidas pelo `process`
 * quando há mais de uma definição e alguma estruturada; a captura com uma só definição estruturada também ganha a chave.
 */
export function requiredEntries(params: RequiredEntriesParams): EventPatch {
  const { data, declarations, role } = params;
  const definitions = definitionsOf(data, declarations).filter((definition) =>
    needsDataEntry({ data, definition, declarations }),
  );
  const several = definitionsOf(data, declarations).length > 1;
  if (definitions.length === 0 || (role === 'throw' && !several)) {
    return {};
  }
  const entry = { ...params, definitions };
  if (role === 'throw') {
    const inputs = [...(data.eventInputs ?? []), ...missingInputs(entry)];
    return alignedPatch({ ...params, data: { ...data, eventInputs: inputs } });
  }
  const outputs = [...(data.eventOutputs ?? []), ...suggestedOutputs(entry)];
  return alignedPatch({ ...params, data: { ...data, eventOutputs: outputs } });
}
