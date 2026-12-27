import type { FieldType } from '@/shared/process/fields';

import type { BlockKind } from '../model/blocks';
import { REPETITION_ROOT } from '../model/expression-roots';
import { instanceData, type NamedReference } from '../model/instance-data';
import type { StepRepetition } from '../model/repetition';
import { ReferenceList } from '../properties/reference-list';

/** O que o processo oferece de cada item que o "para cada" abre, com os nomes que a validação aceita (ADR 0041). */
const REPETITION_DATA: readonly NamedReference[] = [
  {
    reference: `${REPETITION_ROOT}.item`,
    meaning: 'o valor do item na lista de origem',
  },
  {
    reference: `${REPETITION_ROOT}.numero`,
    meaning: 'o número do item, a partir de 1',
  },
  {
    reference: `${REPETITION_ROOT}.total`,
    meaning: 'quantos itens a lista tem',
  },
  {
    reference: `${REPETITION_ROOT}.criadas`,
    meaning: 'quantos itens já abriram, até agora',
  },
  {
    reference: `${REPETITION_ROOT}.ativas`,
    meaning: 'quantos itens estão abertos',
  },
  {
    reference: `${REPETITION_ROOT}.concluidas`,
    meaning: 'quantos itens já terminaram',
  },
];

/** Os tipos de campo sem expressão de valor inicial. */
const WITHOUT_INITIAL: ReadonlySet<FieldType> = new Set(['group', 'file']);

export interface RepetitionDataProps {
  readonly kind: BlockKind;
  /** Como a etapa de pessoa se repete; sem ela, a etapa abre uma tarefa só. */
  readonly repetition?: StepRepetition;
  /** O tipo do campo cujo valor inicial se escreve. */
  readonly type: FieldType;
}

/**
 * Os dados da repetição que o valor inicial de um campo do "para cada" ou da etapa que se repete pode ler: o item, o
 * número dele e as contagens, lidos quando o item abre. Fora de um bloco que repete, e no campo sem valor inicial, não
 * mostra nada.
 */
export function RepetitionData({
  kind,
  repetition,
  type,
}: Readonly<RepetitionDataProps>) {
  const repeats = kind === 'for-each' || repetition !== undefined;
  if (!repeats || WITHOUT_INITIAL.has(type)) {
    return null;
  }
  return (
    <details>
      <summary className="small fw-semibold">
        {repetition === undefined
          ? 'Dados de cada item'
          : 'Dados de cada instância'}
      </summary>
      <ReferenceList
        references={
          repetition === undefined
            ? REPETITION_DATA
            : instanceData(repetition.source.kind)
        }
      />
      <p className="small text-body-secondary mt-2 mb-0">
        Num campo de texto, escreva o número como{' '}
        <code>{`string(int(${REPETITION_ROOT}.numero))`}</code>.
      </p>
    </details>
  );
}
