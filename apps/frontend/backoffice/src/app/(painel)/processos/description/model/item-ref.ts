/** Um bloco, um ramo ou um campo pelos identificadores temporários da proposta. */
export interface ItemRef {
  readonly nodeId: string;
  readonly branchId?: string;
  readonly fieldId?: string;
}

/** A chave de um item nos mapas de identificadores: ramo e campo só são únicos dentro do bloco deles. */
export function itemKey({
  nodeId,
  branchId = '',
  fieldId = '',
}: ItemRef): string {
  return JSON.stringify([nodeId, branchId, fieldId]);
}
