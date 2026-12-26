import type { FieldType, StepField } from '@/shared/process/fields';
import type { FileRules } from '@/shared/process/file-reference';
import { MAX_FILE_BYTES } from '@/shared/process/file-types';
import type { ListItemType } from '@/shared/process/item-values';

import type { BlockKind, Graph, GraphEdge, GraphNode } from './blocks';
import { updateBlockData } from './editing';
import { withFollowedRules } from './field-visibility';
import type { Option } from './fields';
import { addSubfield, withoutInitial } from './group-fields';
import { isScriptResult, returnsResults } from './script-blocks';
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
  { value: 'group', label: 'Grupo que se repete' },
  { value: 'file', label: 'Arquivo' },
];

export function fieldTypeLabel(type: FieldType): string {
  return FIELD_TYPE_OPTIONS.find(({ value }) => value === type)?.label ?? type;
}

/** Quantos subcampos o grupo tem, em texto. */
function subfieldCount(field: StepField): string {
  const count = field.fields?.length ?? 0;
  return count === 1 ? '1 subcampo' : `${count} subcampos`;
}

/** Tipo, tamanho do grupo e obrigatoriedade do campo em texto, como "Número, obrigatório". */
export function fieldDetails(field: StepField): string {
  const details = [fieldTypeLabel(field.type)];
  if (field.type === 'group') {
    details.push(subfieldCount(field));
  }
  if (field.required) {
    details.push('obrigatório');
  }
  return details.join(', ');
}

/** Os campos de um bloco sem pessoa não são preenchidos por ninguém. */
export function hasPerson(kind: BlockKind): boolean {
  return !WITHOUT_A_PERSON.has(kind);
}

export interface FieldTypeOptionsParams {
  readonly kind: BlockKind;
  /** A etapa abre uma tarefa por instância, e o resultado dela é uma lista por campo, como no "para cada". */
  readonly repeated?: boolean;
  /** O tipo que o campo já tem, que continua na lista para aparecer. */
  readonly current: FieldType;
}

/** Os tipos que o resultado de cada item do "para cada" e de cada instância não pode ter. */
const NOT_IN_REPETITION: ReadonlySet<FieldType> = new Set(['list', 'group']);

/** Os tipos que um script não devolve. */
const NOT_FROM_A_SCRIPT: ReadonlySet<FieldType> = new Set(
  FIELD_TYPE_OPTIONS.map(({ value }) => value).filter(
    (type) => !isScriptResult(type),
  ),
);

/** Os blocos sem pessoa, onde ninguém envia arquivo (ADR 0053). */
const WITHOUT_A_PERSON: ReadonlySet<BlockKind> = new Set([
  'automated-task',
  'script-task',
  'send-message',
]);

/**
 * Os tipos que o campo de um bloco pode ter. O resultado de cada item do "para cada" e de cada instância da etapa que se
 * repete não pode ser lista nem grupo, que dariam lista de listas (ADR 0041), e o do script é um valor simples; o campo
 * que já está no documento mantém a opção, e a validação o aponta.
 */
export function fieldTypeOptions({
  kind,
  repeated = false,
  current,
}: FieldTypeOptionsParams): readonly Option<FieldType>[] {
  const refused = repeated ? NOT_IN_REPETITION : refusedTypes(kind);
  if (refused.size === 0) {
    return FIELD_TYPE_OPTIONS;
  }
  return FIELD_TYPE_OPTIONS.filter(
    ({ value }) => value === current || !refused.has(value),
  );
}

function refusedTypes(kind: BlockKind): ReadonlySet<FieldType> {
  if (kind === 'for-each') {
    return NOT_IN_REPETITION;
  }
  if (returnsResults(kind)) {
    return NOT_FROM_A_SCRIPT;
  }
  return WITHOUT_A_PERSON.has(kind) ? new Set(['file']) : new Set();
}

/** Tipos dos itens de uma lista de valores, com o nome que a tela mostra. */
export const ITEM_TYPE_OPTIONS: readonly Option<ListItemType>[] = [
  { value: 'text', label: 'Texto' },
  { value: 'number', label: 'Número' },
  { value: 'date', label: 'Data' },
];

/** O tipo dos itens com que a lista de valores nasce. */
const DEFAULT_ITEM_TYPE: ListItemType = 'text';

/** O que o campo de arquivo novo aceita. */
export const DEFAULT_FILE_RULES: FileRules = {
  types: ['pdf', 'image'],
  maxBytes: MAX_FILE_BYTES,
};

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
 * Só a lista de opções tem opções, só o grupo tem subcampos, só a lista de valores tem o tipo dos itens e só o texto tem
 * a conferência por API: trocar o tipo cria o que o tipo novo pede ou tira o que sobrou do anterior.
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
  if (changed.type === 'group') {
    return { ...withoutInitial(base), fields: changed.fields ?? [] };
  }
  if (changed.type === 'list') {
    return { ...base, itemType: changed.itemType ?? DEFAULT_ITEM_TYPE };
  }
  if (changed.type === 'file') {
    return {
      ...withoutInitial(base),
      file: changed.file ?? DEFAULT_FILE_RULES,
    };
  }
  if (changed.type === 'text' && changed.check) {
    return { ...base, check: changed.check };
  }
  return changed.type === 'choice'
    ? { ...base, options: changed.options ?? [] }
    : base;
}

export interface NewStepFieldParams {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  /** Id do primeiro subcampo, com que o grupo nasce. */
  readonly subfieldId?: string;
}

/**
 * Campo novo, opcional, já com o que o tipo pede: a lista de opções vazia, o tipo dos itens padrão ou um subcampo de
 * texto, para o grupo não nascer inválido.
 */
export function newStepField({
  id,
  label,
  type,
  subfieldId,
}: NewStepFieldParams): StepField {
  const field: StepField = { id, label, type: 'text', required: false };
  const fields =
    subfieldId === undefined
      ? undefined
      : addSubfield({ fields: [], id: subfieldId });
  return patchedField({ field, patch: { type, fields } });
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
