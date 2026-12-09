import type { ProcessSummary } from '@/shared/api/process-contract';

export interface AddressRequestParams {
  /** Os processos em uso do espaço. */
  readonly live: readonly ProcessSummary[];
  readonly archived: readonly ProcessSummary[];
  /** Id pedido no endereço da página; `null` quando o endereço não pede nenhum. */
  readonly requestedId: string | null;
}

export interface AddressRequest {
  /** Id do processo pedido, quando ele pode ser aberto. */
  readonly definitionId?: string;
  /** Aviso para a tela, quando o pedido não pode ser atendido. */
  readonly notice?: string;
}

/** O que fazer com o processo pedido no endereço: abrir, ou avisar que ele não existe ou está arquivado. */
export function resolveAddressRequest(
  params: AddressRequestParams,
): AddressRequest {
  const { live, archived, requestedId } = params;
  if (requestedId === null) {
    return {};
  }
  if (live.some((process) => process.id === requestedId)) {
    return { definitionId: requestedId };
  }
  const archivedProcess = archived.find(
    (process) => process.id === requestedId,
  );
  if (archivedProcess !== undefined) {
    return {
      notice: `O processo ${archivedProcess.name} está arquivado. Restaure-o em "Arquivados" para abrir.`,
    };
  }
  return {
    notice:
      'O processo pedido no endereço não existe neste espaço. Outro processo foi aberto no lugar.',
  };
}

export interface OpenDefinitionParams {
  readonly live: readonly ProcessSummary[];
  /** Ids candidatos, do mais prioritário para o menos; os que não são de processo em uso são ignorados. */
  readonly candidates: readonly (string | null | undefined)[];
}

/** Processo aberto: o primeiro candidato que é de um processo em uso ou, sem nenhum, o primeiro da lista. */
export function openDefinition(
  params: OpenDefinitionParams,
): ProcessSummary | undefined {
  const { live, candidates } = params;
  for (const candidate of candidates) {
    const found = live.find((process) => process.id === candidate);
    if (found !== undefined) {
      return found;
    }
  }
  return live[0];
}

export interface NeighborParams {
  readonly live: readonly ProcessSummary[];
  readonly definitionId: string;
}

/** Processo que passa a ser o aberto quando `definitionId` sai da lista: o seguinte ou, no fim da lista, o anterior. */
export function neighborDefinition(
  params: NeighborParams,
): ProcessSummary | undefined {
  const { live, definitionId } = params;
  const index = live.findIndex((process) => process.id === definitionId);
  if (index < 0) {
    return undefined;
  }
  return live[index + 1] ?? live[index - 1];
}
