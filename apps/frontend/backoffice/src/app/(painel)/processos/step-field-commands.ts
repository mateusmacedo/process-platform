import {
  insertStepField,
  moveStepField,
  removeStepField,
} from './model/step-field-order';
import { updateStepField } from './model/step-fields';
import type {
  InsertStepFieldChange,
  MoveStepFieldChange,
  RemoveStepFieldChange,
  StepFieldCommands,
  UpdateStepFieldChange,
} from './properties/panel-commands';
import type { GraphChange } from './use-document-history';

export interface StepFieldCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
}

/**
 * Campos a preencher de uma etapa: criar, editar, mover e remover, cada um como um passo do histórico. A `key` junta a
 * digitação seguida na mesma propriedade do mesmo campo ou subcampo num passo só.
 *
 * WHY: o id do campo novo nasce antes do `change`: o React pode rodar a atualização duas vezes, e quem criou precisa do
 * id que ficou no documento.
 */
export function createStepFieldCommands({
  change,
  createId,
}: Readonly<StepFieldCommandsParams>): StepFieldCommands {
  function insertField({
    nodeId,
    type,
    index,
  }: Readonly<InsertStepFieldChange>) {
    const fieldId = createId();
    const subfieldId = type === 'group' ? createId() : undefined;
    change({
      update: (current) =>
        insertStepField({
          graph: current,
          nodeId,
          fieldId,
          type,
          index,
          subfieldId,
        }),
    });
    return fieldId;
  }

  function moveField({
    nodeId,
    fieldId,
    toIndex,
  }: Readonly<MoveStepFieldChange>) {
    change({
      update: (current) =>
        moveStepField({ graph: current, nodeId, fieldId, toIndex }),
    });
  }

  function updateField({
    nodeId,
    fieldId,
    patch,
    pinned,
    discrete,
    mergeKey = Object.keys(patch).join(','),
  }: Readonly<UpdateStepFieldChange>) {
    change({
      update: (current) =>
        updateStepField({ graph: current, nodeId, fieldId, patch, pinned }),
      key: discrete ? undefined : `step-field:${nodeId}:${fieldId}:${mergeKey}`,
    });
  }

  function removeField({ nodeId, fieldId }: Readonly<RemoveStepFieldChange>) {
    change({
      update: (current) => removeStepField({ graph: current, nodeId, fieldId }),
    });
  }

  return {
    createFieldId: createId,
    insertStepField: insertField,
    moveStepField: moveField,
    updateStepField: updateField,
    removeStepField: removeField,
  };
}
