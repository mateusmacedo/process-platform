import {
  isCheckPath,
  MAX_CHECK_MESSAGE,
  MAX_CHECKED_FIELDS,
} from '@/shared/process/field-check';
import {
  MAX_GROUP_FIELDS,
  type StepField,
  SUBFIELD_TYPES,
} from '@/shared/process/fields';
import { MAX_FILE_BYTES } from '@/shared/process/file-types';

import { nameKey } from './names';

/** O que há de errado com o nome de um campo: está em branco ou repete o de um campo anterior do bloco. */
export type FieldNameProblem = 'blank' | 'repeated';

/** O grupo sem nenhum subcampo ou com mais do que o processo aceita. */
export type GroupSizeProblem = 'empty' | 'too-many';

export interface SubfieldProblems extends StepFieldProblems {
  /** O tipo do subcampo não é dos que o grupo aceita. */
  readonly unsupported: boolean;
}

export interface GroupProblems {
  readonly size: GroupSizeProblem | null;
  readonly subfields: readonly SubfieldProblems[];
}

/** O que falta na conferência por API de um campo. */
export interface CheckProblems {
  readonly connection: boolean;
  readonly path: boolean;
  readonly message: boolean;
  /** A etapa já tem o máximo de campos com conferência antes deste. */
  readonly excess: boolean;
}

export interface StepFieldProblems {
  readonly field: StepField;
  /** Posição do campo no bloco, a partir de 1. */
  readonly position: number;
  readonly name: FieldNameProblem | null;
  /** A lista de opções não tem nenhuma opção escrita. */
  readonly lacksOptions: boolean;
  /** O campo de arquivo está sem nenhum tipo aceito. */
  readonly lacksFileTypes: boolean;
  /** O tamanho máximo do campo de arquivo não está entre 1 byte e 500 KB. */
  readonly badFileSize: boolean;
  /** Só o campo com conferência por API tem. */
  readonly check?: CheckProblems;
  /** Só o campo do tipo grupo tem. */
  readonly group?: GroupProblems;
}

/** A lista de opções só serve com ao menos uma opção escrita; sem isso, o campo nunca recebe valor. */
function lacksOptions(field: StepField): boolean {
  if (field.type !== 'choice') {
    return false;
  }
  const options = field.options ?? [];
  return options.every((option) => option.trim() === '');
}

function lacksFileTypes(field: StepField): boolean {
  return field.type === 'file' && (field.file?.types.length ?? 0) === 0;
}

function badFileSize(field: StepField): boolean {
  if (field.type !== 'file') {
    return false;
  }
  const size = field.file?.maxBytes ?? 0;
  return size < 1 || size > MAX_FILE_BYTES;
}

interface CheckedFieldParams {
  readonly field: StepField;
  /** Quantos campos com conferência vêm antes deste. */
  readonly before: number;
}

function checkProblems({
  field,
  before,
}: CheckedFieldParams): CheckProblems | undefined {
  const { check } = field;
  if (check === undefined) {
    return undefined;
  }
  const message = check.message.trim();
  return {
    connection: check.connectionId === '',
    path: !isCheckPath(check.path),
    message: message === '' || message.length > MAX_CHECK_MESSAGE,
    excess: before >= MAX_CHECKED_FIELDS,
  };
}

function isBrokenCheck(check: CheckProblems | undefined): boolean {
  return check !== undefined && Object.values(check).includes(true);
}

/** Quantos campos, do topo e de linha, pedem conferência. */
export function countChecks(fields: readonly StepField[]): number {
  let count = 0;
  for (const field of fields) {
    count += field.check === undefined ? 0 : 1;
    count += countChecks(field.fields ?? []);
  }
  return count;
}

function groupSize(count: number): GroupSizeProblem | null {
  if (count === 0) {
    return 'empty';
  }
  return count > MAX_GROUP_FIELDS ? 'too-many' : null;
}

function groupProblems(
  field: StepField,
  checkedBefore: number,
): GroupProblems | undefined {
  if (field.type !== 'group') {
    return undefined;
  }
  const fields = field.fields ?? [];
  const accepted: readonly string[] = SUBFIELD_TYPES;
  const subfields = stepFieldProblems(fields, checkedBefore).map(
    (problems) => ({
      ...problems,
      unsupported: !accepted.includes(problems.field.type),
    }),
  );
  return { size: groupSize(fields.length), subfields };
}

function isBrokenSubfield(subfield: SubfieldProblems): boolean {
  return subfield.unsupported || isIncomplete(subfield);
}

/** Diz se o painel já vê algo a corrigir no campo, inclusive nos subcampos de um grupo. */
export function isIncomplete(problems: StepFieldProblems): boolean {
  const { name, lacksOptions: withoutOptions, group } = problems;
  if (
    name !== null ||
    withoutOptions ||
    problems.lacksFileTypes ||
    problems.badFileSize ||
    isBrokenCheck(problems.check)
  ) {
    return true;
  }
  return (
    group !== undefined &&
    (group.size !== null || group.subfields.some(isBrokenSubfield))
  );
}

/**
 * O que falta em cada campo, na ordem da lista, para o aviso ao lado do campo no painel.
 */
export function stepFieldProblems(
  fields: readonly StepField[],
  checkedBefore = 0,
): StepFieldProblems[] {
  const seen = new Set<string>();
  let checked = checkedBefore;
  const problems: StepFieldProblems[] = [];
  for (const [index, field] of fields.entries()) {
    const key = nameKey(field.label);
    let name: FieldNameProblem | null = null;
    if (key === '') {
      name = 'blank';
    } else if (seen.has(key)) {
      name = 'repeated';
    }
    seen.add(key);
    const check = checkProblems({ field, before: checked });
    if (check !== undefined) {
      checked += 1;
    }
    const group = groupProblems(field, checked);
    checked += countChecks(field.fields ?? []);
    problems.push({
      field,
      position: index + 1,
      name,
      lacksOptions: lacksOptions(field),
      lacksFileTypes: lacksFileTypes(field),
      badFileSize: badFileSize(field),
      check,
      group,
    });
  }
  return problems;
}
