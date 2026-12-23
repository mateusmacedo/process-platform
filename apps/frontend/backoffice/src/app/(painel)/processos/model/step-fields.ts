import {
  FIELD_TYPES,
  type FieldType,
  type StepField,
} from '@/shared/process/fields';
import {
  LIST_ITEM_TYPES,
  type ListItemType,
} from '@/shared/process/item-values';
import {
  isFilledText,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import type { BlockKind, Graph, GraphEdge, GraphNode } from './blocks';
import { updateBlockData } from './editing';
import { withFollowedRules } from './field-visibility';
import type { Option } from './fields';
import { withRenamedField } from './step-field-keys';

/** Tipos de campo com o nome que a tela mostra, na ordem da lista. */
export const FIELD_TYPE_OPTIONS: readonly Option<FieldType>[] = [
  { value: 'text', label: 'Texto curto' },
  { value: 'long-text', label: 'Texto longo' },
  { value: 'number', label: 'Número' },
  { value: 'date', label: 'Data' },
  { value: 'choice', label: 'Lista de opções' },
  { value: 'list', label: 'Lista de valores' },
  { value: 'checkbox', label: 'Caixa de marcação' },
];

export function fieldTypeLabel(type: FieldType): string {
  return FIELD_TYPE_OPTIONS.find(({ value }) => value === type)?.label ?? type;
}

/** Tipo e obrigatoriedade do campo em texto, como "Número, obrigatório". */
export function fieldDetails(field: StepField): string {
  const type = fieldTypeLabel(field.type);
  return field.required ? `${type}, obrigatório` : type;
}

export interface FieldTypeOptionsParams {
  readonly kind: BlockKind;
  /** O tipo que o campo já tem, que continua na lista para aparecer. */
  readonly current: FieldType;
}

/**
 * Os tipos que o campo de um bloco pode ter. O resultado de cada item do "para cada" não pode ser uma lista, que daria
 * lista de listas (ADR 0041); o campo de lista que já está no documento mantém a opção, e a validação o aponta.
 */
export function fieldTypeOptions({
  kind,
  current,
}: FieldTypeOptionsParams): readonly Option<FieldType>[] {
  if (kind !== 'for-each' || current === 'list') {
    return FIELD_TYPE_OPTIONS;
  }
  return FIELD_TYPE_OPTIONS.filter((option) => option.value !== 'list');
}

/** Tipos dos itens de uma lista de valores, com o nome que a tela mostra. */
export const ITEM_TYPE_OPTIONS: readonly Option<ListItemType>[] = [
  { value: 'text', label: 'Texto' },
  { value: 'number', label: 'Número' },
  { value: 'date', label: 'Data' },
];

/** O tipo dos itens com que a lista de valores nasce. */
const DEFAULT_ITEM_TYPE: ListItemType = 'text';

/** Chave, valor inicial e regra de exibição como estão no rascunho, mesmo ainda errados: é a validação que os aponta. */
function optionalData(
  value: UnknownRecord,
): Pick<StepField, 'key' | 'initial' | 'visibleWhen'> {
  const data: { key?: string; initial?: string; visibleWhen?: string } = {};
  if (typeof value.key === 'string' && value.key !== '') {
    data.key = value.key;
  }
  if (typeof value.initial === 'string' && value.initial !== '') {
    data.initial = value.initial;
  }
  if (typeof value.visibleWhen === 'string' && value.visibleWhen.trim()) {
    data.visibleWhen = value.visibleWhen;
  }
  return data;
}

function textsOf(value: unknown): string[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter((item) => typeof item === 'string');
}

interface TypeDataParams {
  readonly type: FieldType;
  /** O campo como está no rascunho. */
  readonly value: UnknownRecord;
}

/** O que só um tipo de campo tem: as opções da lista e o tipo dos itens da lista de valores, quando conhecido. */
function typeData({ type, value }: TypeDataParams): Partial<StepField> {
  if (type === 'choice') {
    return { options: textsOf(value.options) };
  }
  if (type !== 'list') {
    return {};
  }
  const itemType = knownOption({
    value: value.itemType,
    options: LIST_ITEM_TYPES,
  });
  return itemType === undefined ? {} : { itemType };
}

/**
 * Campo lido de um rascunho. Aceita o campo ainda incompleto (sem nome, lista sem opções, lista de valores sem o tipo
 * dos itens), porque o rascunho guarda o trabalho pela metade e é a validação que aponta o que falta; só sai o que não
 * dá para editar: sem id ou de tipo desconhecido.
 */
function toStepField(value: unknown): StepField | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const type = knownOption({ value: value.type, options: FIELD_TYPES });
  if (typeof value.label !== 'string' || type === undefined) {
    return null;
  }
  return {
    id: value.id,
    label: value.label,
    type,
    required: value.required === true,
    ...optionalData(value),
    ...typeData({ type, value }),
  };
}

/** Campos legíveis de uma lista salva, sem id repetido (fica o primeiro). */
export function readStepFields(items: readonly unknown[]): StepField[] {
  const ids = new Set<string>();
  const fields: StepField[] = [];
  for (const item of items) {
    const field = toStepField(item);
    if (field !== null && !ids.has(field.id)) {
      ids.add(field.id);
      fields.push(field);
    }
  }
  return fields;
}

export interface BlockParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly nodeId: string;
}

export interface ChangeFieldsParams<N extends GraphNode, E extends GraphEdge>
  extends BlockParams<N, E> {
  readonly change: (fields: readonly StepField[]) => readonly StepField[];
}

/** O grafo com os campos do bloco trocados; o mesmo grafo quando o bloco não existe ou nada mudou. */
export function withStepFields<N extends GraphNode, E extends GraphEdge>(
  params: ChangeFieldsParams<N, E>,
): Graph<N, E> {
  const { graph, nodeId, change } = params;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (!node) {
    return graph;
  }
  const current = node.data.fields ?? [];
  const fields = withFollowedRules({
    before: current,
    after: change(current),
  });
  const unchanged =
    fields.length === current.length &&
    fields.every((field, index) => field === current[index]);
  return unchanged
    ? graph
    : updateBlockData({ graph, nodeId, patch: { fields } });
}

/** O que dá para mudar num campo; o id, que identifica o valor preenchido, não muda. */
export type StepFieldPatch = Partial<Omit<StepField, 'id'>>;

interface PatchedFieldParams {
  readonly field: StepField;
  readonly patch: StepFieldPatch;
}

/**
 * Só a lista de opções tem opções, e só a lista de valores tem o tipo dos itens: trocar o tipo cria a lista vazia ou o
 * tipo dos itens padrão (texto), ou tira o que sobrou do tipo anterior.
 *
 * NOTE: a chave, o valor inicial e a regra apagados saem do campo, em vez de ficarem como texto vazio.
 */
function patchedField({ field, patch }: PatchedFieldParams): StepField {
  const changed = { ...field, ...patch };
  let base: StepField = {
    id: field.id,
    label: changed.label,
    type: changed.type,
    required: changed.required,
  };
  if (changed.key) {
    base = { ...base, key: changed.key };
  }
  if (changed.initial) {
    base = { ...base, initial: changed.initial };
  }
  if (changed.visibleWhen?.trim()) {
    base = { ...base, visibleWhen: changed.visibleWhen };
  }
  if (changed.type === 'list') {
    return { ...base, itemType: changed.itemType ?? DEFAULT_ITEM_TYPE };
  }
  return changed.type === 'choice'
    ? { ...base, options: changed.options ?? [] }
    : base;
}

export interface NewStepFieldParams {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
}

/** Campo novo, opcional, já com o que o tipo pede: a lista de opções vazia ou o tipo dos itens padrão. */
export function newStepField({
  id,
  label,
  type,
}: NewStepFieldParams): StepField {
  const field: StepField = { id, label, type: 'text', required: false };
  return patchedField({ field, patch: { type } });
}

export interface UpdateStepFieldParams<N extends GraphNode, E extends GraphEdge>
  extends BlockParams<N, E> {
  readonly fieldId: string;
  readonly patch: StepFieldPatch;
  /** Chave a gravar no campo que a regra nova passa a citar, na mesma mudança. */
  readonly pinned?: PinnedKey;
}

export interface PinnedKey {
  readonly fieldId: string;
  readonly key: string;
}

function withPinnedKey(
  fields: readonly StepField[],
  pinned: PinnedKey | undefined,
): readonly StepField[] {
  return pinned === undefined
    ? fields
    : fields.map((field) =>
        field.id === pinned.fieldId ? { ...field, key: pinned.key } : field,
      );
}

/** O campo alterado; o nome novo não muda a chave dos outros campos do bloco. */
export function updateStepField<N extends GraphNode, E extends GraphEdge>(
  params: UpdateStepFieldParams<N, E>,
): Graph<N, E> {
  const { fieldId, patch, pinned } = params;
  return withStepFields({
    ...params,
    change: (current) => {
      const before = withPinnedKey(current, pinned);
      const after = before.map((field) =>
        field.id === fieldId ? patchedField({ field, patch }) : field,
      );
      return patch.label === undefined
        ? after
        : withRenamedField({ before, after, fieldId });
    },
  });
}
