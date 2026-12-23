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
 * digitação seguida na mesma propriedade do mesmo campo num passo só.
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
    change({
      update: (current) =>
        insertStepField({ graph: current, nodeId, fieldId, type, index }),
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
  }: Readonly<UpdateStepFieldChange>) {
    const properties = Object.keys(patch).join(',');
    change({
      update: (current) =>
        updateStepField({ graph: current, nodeId, fieldId, patch, pinned }),
      key: discrete
        ? undefined
        : `step-field:${nodeId}:${fieldId}:${properties}`,
    });
  }

  function removeField({ nodeId, fieldId }: Readonly<RemoveStepFieldChange>) {
    change({
      update: (current) => removeStepField({ graph: current, nodeId, fieldId }),
    });
  }

  return {
    insertStepField: insertField,
    moveStepField: moveField,
    updateStepField: updateField,
    removeStepField: removeField,
  };
}
