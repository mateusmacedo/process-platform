import { NOTE_DATA_KEY } from '@/shared/process/data-keys';

import type { GraphNode } from './blocks';
import type { OfferedData, OfferedStep } from './data-catalog';
import { isRepeated } from './repeated-steps';

/** Como ler os dados de uma etapa que se repete, dito junto do nome dela. */
export const REPEATED_DATA_NOTE =
  'A etapa se repete: cada dado é uma lista, com uma posição por instância, e fica vazia a posição de quem não respondeu.';

const NOTE_DATA: OfferedData = {
  key: NOTE_DATA_KEY,
  label: 'Parecer',
  type: 'list',
};

export interface WithRepeatedDataParams {
  readonly node: GraphNode;
  /** A etapa com os dados que ela ofereceria se abrisse uma tarefa só. */
  readonly step: OfferedStep;
}

/** O que a etapa oferece às seguintes: na que se repete, todo dado é uma lista, e a tarefa de pessoa tem o parecer. */
export function withRepeatedData({
  node,
  step,
}: WithRepeatedDataParams): OfferedStep {
  if (!isRepeated(node)) {
    return step;
  }
  const data: OfferedData[] = step.data
    .filter(({ key }) => key !== NOTE_DATA_KEY)
    .map((each) => ({ ...each, type: 'list' }));
  data.push(NOTE_DATA);
  return { ...step, data, note: REPEATED_DATA_NOTE };
}
