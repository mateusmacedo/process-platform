import { setActivityInput } from './model/activity-inputs';
import {
  addMapping,
  removeMapping,
  updateMapping,
} from './model/data-mappings';
import type {
  AddMappingChange,
  RemoveMappingChange,
  SetActivityInputChange,
  UpdateMappingChange,
} from './properties/panel-commands';
import type { GraphChange } from './use-document-history';

export interface MappingCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
}

/**
 * Entradas e saídas de dados de um subprocesso (criar, editar e remover) e as expressões da entrada da atividade, cada
 * um como um passo do histórico. A `key` junta a digitação seguida na mesma propriedade do mesmo dado num passo só.
 */
export function createMappingCommands({
  change,
  createId,
}: Readonly<MappingCommandsParams>) {
  function add({ nodeId, list, key }: Readonly<AddMappingChange>) {
    change({
      update: (current) =>
        addMapping({ graph: current, nodeId, list, key, createId }),
    });
  }

  function update({
    nodeId,
    list,
    mappingId,
    patch,
  }: Readonly<UpdateMappingChange>) {
    const properties = Object.keys(patch).join(',');
    change({
      update: (current) =>
        updateMapping({ graph: current, nodeId, list, mappingId, patch }),
      key: `mapping:${nodeId}:${list}:${mappingId}:${properties}`,
    });
  }

  function remove({ nodeId, list, mappingId }: Readonly<RemoveMappingChange>) {
    change({
      update: (current) =>
        removeMapping({ graph: current, nodeId, list, mappingId }),
    });
  }

  function setInput({
    nodeId,
    key,
    expression,
  }: Readonly<SetActivityInputChange>) {
    change({
      update: (current) =>
        setActivityInput({ graph: current, nodeId, key, expression, createId }),
      key: `activity-input:${nodeId}:${key}`,
    });
  }

  return {
    addMapping: add,
    updateMapping: update,
    removeMapping: remove,
    setActivityInput: setInput,
  };
}
