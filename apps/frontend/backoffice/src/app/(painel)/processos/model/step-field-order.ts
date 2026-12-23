import { FIELD_PREFIX, stepFieldName } from '@/shared/process/field-keys';
import type { FieldType, StepField } from '@/shared/process/fields';

import type { Graph, GraphEdge, GraphNode } from './blocks';
import { suggestedName } from './names';
import { lastingKeys, withKeptKeys } from './step-field-keys';
import { type BlockParams, newStepField, withStepFields } from './step-fields';

interface PlaceFieldParams {
  readonly fields: readonly StepField[];
  readonly fieldId: string;
  /** Posição do campo na lista pronta, a partir de 0. */
  readonly toIndex: number;
}

function placed({
  fields,
  fieldId,
  toIndex,
}: PlaceFieldParams): readonly StepField[] {
  const field = fields.find((candidate) => candidate.id === fieldId);
  if (field === undefined) {
    return fields;
  }
  const others = fields.filter((candidate) => candidate.id !== fieldId);
  const after = [...others.slice(0, toIndex), field, ...others.slice(toIndex)];
  return withKeptKeys({ fields: after, previous: lastingKeys(fields) });
}

export interface InsertStepFieldParams<N extends GraphNode, E extends GraphEdge>
  extends BlockParams<N, E> {
  readonly fieldId: string;
  readonly type: FieldType;
  /** Id do primeiro subcampo, quando o campo é um grupo. */
  readonly subfieldId?: string;
  /** Posição do campo novo, a partir de 0; igual à quantidade de campos, ele vai para o fim. */
  readonly index: number;
}

interface OtherNamesParams {
  readonly fields: readonly StepField[];
  /** Posição, a partir de 0, em que entra o campo novo. */
  readonly index: number;
}

/** O nome com que a tela mostra cada campo depois da inclusão: o campo sem nome aparece pela posição nova dele. */
function namesAfterInsert({
  fields,
  index,
}: OtherNamesParams): readonly string[] {
  return fields.map((field, current) =>
    stepFieldName({
      field,
      position: current < index ? current + 1 : current + 2,
    }),
  );
}

/** Campo novo do tipo pedido, na posição pedida, com um nome provisório que nenhum outro campo do bloco mostra. */
export function insertStepField<N extends GraphNode, E extends GraphEdge>(
  params: InsertStepFieldParams<N, E>,
): Graph<N, E> {
  const { fieldId, type, index, subfieldId } = params;
  return withStepFields({
    ...params,
    change: (fields) => {
      const taken = namesAfterInsert({ fields, index });
      const label = suggestedName({ prefix: FIELD_PREFIX, taken });
      const created = newStepField({ id: fieldId, label, type, subfieldId });
      return placed({ fields: [...fields, created], fieldId, toIndex: index });
    },
  });
}

export interface MoveStepFieldParams<N extends GraphNode, E extends GraphEdge>
  extends BlockParams<N, E> {
  readonly fieldId: string;
  /** Posição do campo depois do movimento, a partir de 0. */
  readonly toIndex: number;
}

/** O campo na posição nova, com os outros na mesma ordem. */
export function moveStepField<N extends GraphNode, E extends GraphEdge>(
  params: MoveStepFieldParams<N, E>,
): Graph<N, E> {
  const { fieldId, toIndex } = params;
  return withStepFields({
    ...params,
    change: (fields) => placed({ fields, fieldId, toIndex }),
  });
}

export interface RemoveStepFieldParams<N extends GraphNode, E extends GraphEdge>
  extends BlockParams<N, E> {
  readonly fieldId: string;
}

export function removeStepField<N extends GraphNode, E extends GraphEdge>(
  params: RemoveStepFieldParams<N, E>,
): Graph<N, E> {
  const { fieldId } = params;
  return withStepFields({
    ...params,
    change: (fields) => {
      const after = fields.filter((field) => field.id !== fieldId);
      return withKeptKeys({ fields: after, previous: lastingKeys(fields) });
    },
  });
}
