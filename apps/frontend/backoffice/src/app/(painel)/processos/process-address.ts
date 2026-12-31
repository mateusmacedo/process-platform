/** Parâmetro do endereço com o processo aberto (`/processos?processo=process-2`), usado no link que vem do quadro. */
export const PROCESS_PARAM = 'processo';
const ADJUSTMENT_PARAMS = ['etapa', 'ajuste', 'versao'] as const;

/** Id do processo pedido no endereço da página; `null` quando o endereço não pede nenhum. */
export function readRequestedProcess(): string | null {
  const requested = new URLSearchParams(window.location.search).get(
    PROCESS_PARAM,
  );
  return requested === null || requested === '' ? null : requested;
}

/**
 * Põe o processo aberto no endereço, sem recarregar a página nem criar entrada nova no histórico.
 *
 * WHY: o Next integra o `replaceState` nativo ao roteador; o endereço muda sem recarregar nem criar entrada nova no
 * histórico do navegador.
 */
export function writeProcessAddress(definitionId: string): void {
  const url = new URL(window.location.href);
  const previous = url.searchParams.get(PROCESS_PARAM);
  if (previous !== null && previous !== definitionId) {
    for (const param of ADJUSTMENT_PARAMS) {
      url.searchParams.delete(param);
    }
  }
  url.searchParams.set(PROCESS_PARAM, definitionId);
  if (url.href === window.location.href) {
    return;
  }
  window.history.replaceState(
    null,
    '',
    `${url.pathname}${url.search}${url.hash}`,
  );
}

/** O pedido "Propor ajuste no processo" que a explicação do caminho põe no endereço. */
export interface AdjustmentRequest {
  readonly processId: string;
  readonly stepId: string;
  readonly version?: string;
}

export function readAdjustmentRequest(): AdjustmentRequest | null {
  const query = new URLSearchParams(window.location.search);
  const processId = readRequestedProcess();
  const stepId = query.get('etapa');
  if (query.get('ajuste') !== '1' || processId === null || !stepId) {
    return null;
  }
  return { processId, stepId, version: query.get('versao') ?? undefined };
}
