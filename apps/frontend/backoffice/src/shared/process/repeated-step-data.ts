import { EXIT_DATA_KEY, NOTE_DATA_KEY } from './data-keys';
import type { StepValue, StepValues } from './fields';

/** O nome do caminho seguido nos dados da etapa, com um caminho só ou com o de cada instância. */
export const EXIT_LABEL = 'Caminho seguido';

/**
 * O nome dos dados que não vêm de um campo: a etapa que se repete guarda o caminho e a observação de cada instância
 * entre os valores, em listas por posição.
 */
export function instanceDataLabels(
  noteLabel: string,
): ReadonlyMap<string, string> {
  return new Map([
    [EXIT_DATA_KEY, EXIT_LABEL],
    [NOTE_DATA_KEY, noteLabel],
  ]);
}

function isBlankList(value: StepValue): boolean {
  return (
    Array.isArray(value) &&
    value.length > 0 &&
    value.every((item) => item === null)
  );
}

/**
 * Os valores sem as listas em que nenhuma instância tem valor.
 *
 * WHY: o serviço guarda a lista mesmo assim, com uma posição vazia por instância, e uma linha só de travessões não diz
 * nada a quem lê; os dados que a tarefa seguinte recebe já vêm sem ela.
 */
export function writtenValues(values: StepValues): StepValues {
  const written: Record<string, StepValue> = {};
  for (const [key, value] of Object.entries(values)) {
    if (!isBlankList(value)) {
      written[key] = value;
    }
  }
  return written;
}
