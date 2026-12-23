import {
  MAX_GROUP_FIELDS,
  type StepField,
  SUBFIELD_TYPES,
} from '@/shared/process/fields';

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

export interface StepFieldProblems {
  readonly field: StepField;
  /** Posição do campo no bloco, a partir de 1. */
  readonly position: number;
  readonly name: FieldNameProblem | null;
  /** A lista de opções não tem nenhuma opção escrita. */
  readonly lacksOptions: boolean;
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

function groupSize(count: number): GroupSizeProblem | null {
  if (count === 0) {
    return 'empty';
  }
  return count > MAX_GROUP_FIELDS ? 'too-many' : null;
}

function groupProblems(field: StepField): GroupProblems | undefined {
  if (field.type !== 'group') {
    return undefined;
  }
  const fields = field.fields ?? [];
  const accepted: readonly string[] = SUBFIELD_TYPES;
  const subfields = stepFieldProblems(fields).map((problems) => ({
    ...problems,
    unsupported: !accepted.includes(problems.field.type),
  }));
  return { size: groupSize(fields.length), subfields };
}

function isBrokenSubfield(subfield: SubfieldProblems): boolean {
  return subfield.unsupported || isIncomplete(subfield);
}

/** Diz se o painel já vê algo a corrigir no campo, inclusive nos subcampos de um grupo. */
export function isIncomplete(problems: StepFieldProblems): boolean {
  const { name, lacksOptions: withoutOptions, group } = problems;
  if (name !== null || withoutOptions) {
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
): StepFieldProblems[] {
  const seen = new Set<string>();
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
    problems.push({
      field,
      position: index + 1,
      name,
      lacksOptions: lacksOptions(field),
      group: groupProblems(field),
    });
  }
  return problems;
}
