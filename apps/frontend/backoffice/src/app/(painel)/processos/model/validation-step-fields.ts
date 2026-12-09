import type { StepField } from '@/shared/process/fields';

import { nameKey } from './names';

/** O que há de errado com o nome de um campo: está em branco ou repete o de um campo anterior do bloco. */
export type FieldNameProblem = 'blank' | 'repeated';

export interface StepFieldProblems {
  readonly field: StepField;
  /** Posição do campo no bloco, a partir de 1. */
  readonly position: number;
  readonly name: FieldNameProblem | null;
  /** A lista de opções não tem nenhuma opção escrita. */
  readonly lacksOptions: boolean;
}

/** A lista de opções só serve com ao menos uma opção escrita; sem isso, o campo nunca recebe valor. */
function lacksOptions(field: StepField): boolean {
  if (field.type !== 'choice') {
    return false;
  }
  const options = field.options ?? [];
  return options.every((option) => option.trim() === '');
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
    });
  }
  return problems;
}
