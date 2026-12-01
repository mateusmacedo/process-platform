import {
  addMapping,
  removeMapping,
  updateMapping,
} from './model/data-mappings';
import type {
  AddMappingChange,
  RemoveMappingChange,
  UpdateMappingChange,
} from './properties/panel-commands';
import type { GraphChange } from './use-document-history';

export interface MappingCommandsParams {
  readonly change: (change: GraphChange) => void;
  readonly createId: () => string;
}

/**
 * Entradas e saídas de dados de um subprocesso: criar, editar e remover, cada um como um passo do histórico. A `key`
 * junta a digitação seguida na mesma propriedade do mesmo dado num passo só.
 */
export function createMappingCommands({
  change,
  createId,
}: Readonly<MappingCommandsParams>) {
  function add({ nodeId, list }: Readonly<AddMappingChange>) {
    change({
      update: (current) =>
        addMapping({ graph: current, nodeId, list, createId }),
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

  return {
    addMapping: add,
    updateMapping: update,
    removeMapping: remove,
  };
}
