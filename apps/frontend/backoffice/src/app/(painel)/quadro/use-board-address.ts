import { useEffect, useEffectEvent, useRef } from 'react';

export const BOARD_PARAM = 'quadro';

/** Id do quadro pedido no endereço da página, ou `null` quando o endereço não pede nenhum. */
export function readRequestedBoard(): string | null {
  return new URLSearchParams(window.location.search).get(BOARD_PARAM);
}

export interface UseBoardAddressParams {
  /** A lista de quadros gravada já foi lida; antes disso o endereço não é tocado. */
  readonly ready: boolean;
  /** Quadro aberto agora. */
  readonly boardId: string;
  /**
   * O endereço passou a pedir outro quadro, porque a pessoa voltou a esta tela por um link. Devolve se o quadro
   * pedido foi aberto; sem isso, ou quando ele não existe, o endereço volta a mostrar o quadro aberto.
   */
  readonly onRequested?: (boardId: string) => boolean;
}

/**
 * Mantém o quadro aberto no endereço (`?quadro=<id>`), para o link copiado de um card abrir no quadro certo, e abre o
 * quadro que o endereço passa a pedir quando a pessoa volta à tela por um link.
 *
 * NOTE: `synced` é o quadro que este hook viu ou deixou no endereço por último; `null` antes da primeira vez.
 *
 * NOTE: `awaited` é o quadro que o endereço pediu e que ainda não é o aberto: enquanto a troca não vale, o endereço
 * fica como está.
 *
 * WHY: o efeito pode rodar de novo antes de a troca pedida valer (o modo estrito do React repete os efeitos); sem a
 * espera por `awaited`, a repetição escreveria o quadro antigo por cima do pedido.
 *
 * WHY: a tela do quadro continua viva enquanto a pessoa visita outra página. Ao voltar por um link (da lista de
 * execuções, do diagrama), o endereço pede outro quadro, e escrever o antigo por cima a levaria ao lugar errado.
 *
 * NOTE: o card do endereço é de outro quadro só quando o endereço já apontava para um quadro.
 *
 * WHY: o Next integra o `replaceState` nativo ao roteador; o endereço muda sem recarregar nem criar entrada nova. O
 * estado é `null` porque, com o `history.state` repassado, o roteador não fica sabendo da escrita e regrava o endereço
 * antigo quando confirma a próxima atualização dele.
 */
export function useBoardAddress(params: UseBoardAddressParams): void {
  const { ready, boardId } = params;
  const synced = useRef<string | null>(null);
  const awaited = useRef<string | null>(null);
  const request = useEffectEvent((requested: string): boolean => {
    return params.onRequested?.(requested) ?? false;
  });

  useEffect(() => {
    if (!ready) {
      return;
    }
    const url = new URL(window.location.href);
    const boardInAddress = url.searchParams.get(BOARD_PARAM);
    if (boardInAddress === boardId) {
      synced.current = boardId;
      awaited.current = null;
      return;
    }
    if (awaited.current !== null && boardInAddress === awaited.current) {
      return;
    }
    const cameFromOutside =
      boardInAddress !== null &&
      synced.current !== null &&
      boardInAddress !== synced.current;
    if (cameFromOutside && request(boardInAddress)) {
      awaited.current = boardInAddress;
      return;
    }
    awaited.current = null;
    url.searchParams.set(BOARD_PARAM, boardId);
    if (boardInAddress !== null) {
      url.searchParams.delete('card');
    }
    synced.current = boardId;
    window.history.replaceState(null, '', url.href);
  }, [ready, boardId]);
}
