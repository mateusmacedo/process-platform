import { useEffect, useEffectEvent, useRef } from 'react';

import type { Board } from './model/board';
import { findByKey } from './model/card-key';
import { BOARD_PARAM } from './use-board-address';

const CARD_PARAM = 'card';

export interface UseCardUrlParams {
  readonly ready: boolean;
  readonly board: Board;
  /** Id do quadro desta tela; com ele, o endereço que pede outro quadro não é lido nem reescrito aqui. */
  readonly boardId?: string;
  /** Código do card aberto no painel, ou `undefined`. */
  readonly openKey: string | undefined;
  readonly onOpen: (cardId: string) => void;
  /** Abre o card arquivado só para leitura; sem ela, o arquivado conta como indisponível. */
  readonly onOpenArchived?: (cardId: string) => void;
  /** O endereço pediu um card que não pode ser aberto; recebe a mensagem para a tela. */
  readonly onUnavailable: (message: string) => void;
}

interface AwaitedOpening {
  readonly key: string;
  /** Código do card que o painel mostrava quando a abertura foi pedida; `null` com o painel fechado. */
  readonly openBefore: string | null;
}

/**
 * Liga o card aberto ao endereço (`?card=QD-12`): abrir o endereço abre o card, e abrir ou fechar o card atualiza o
 * endereço sem recarregar a página. A leitura espera `ready`, porque o card pode estar só no quadro gravado, e se
 * repete quando a pessoa volta a esta tela por um link que pede outro card.
 *
 * NOTE: `synced` é o código que este hook leu ou deixou no endereço por último; `undefined` antes da primeira leitura.
 *
 * NOTE: `awaited` é a abertura pedida pelo endereço que ainda não chegou ao painel: o código pedido e o que estava
 * aberto no pedido.
 *
 * NOTE: `openFromAddress` abre o card do endereço; devolve se ele foi aberto no painel, que é quando o código fica no
 * endereço.
 *
 * WHY: enquanto o endereço pede outro quadro, quem age é a troca de quadro. Ler ou escrever o card nesse caso
 * poria no endereço o card do quadro antigo.
 *
 * WHY: o efeito pode rodar de novo antes de o painel abrir o card pedido (o modo estrito do React repete os efeitos);
 * sem a espera por `awaited`, a repetição escreveria no endereço o card que estava aberto antes.
 *
 * WHY: a tela do quadro continua viva enquanto a pessoa visita outra página; o código que ela não escreveu chegou por
 * um link, e é ele que vale.
 *
 * WHY: o Next integra o `replaceState` nativo ao roteador; o endereço muda sem recarregar nem criar entrada nova no
 * histórico do navegador.
 */
export function useCardUrl(params: UseCardUrlParams): void {
  const { ready, openKey, boardId } = params;
  const synced = useRef<string | null | undefined>(undefined);
  const awaited = useRef<AwaitedOpening | null>(null);

  const openFromAddress = useEffectEvent((key: string): boolean => {
    const found = findByKey({ board: params.board, key });
    if (found.kind === 'live') {
      params.onOpen(found.cardId);
      return true;
    }
    if (found.kind === 'archived' && params.onOpenArchived) {
      params.onOpenArchived(found.cardId);
      return false;
    }
    params.onUnavailable(
      found.kind === 'archived'
        ? `O card ${key.toUpperCase()} está arquivado. Restaure-o em "Arquivados" para abrir.`
        : `O card ${key} não existe neste quadro.`,
    );
    return false;
  });

  useEffect(() => {
    if (!ready) {
      return;
    }
    const url = new URL(window.location.href);
    const boardInAddress = url.searchParams.get(BOARD_PARAM);
    if (
      boardId !== undefined &&
      boardInAddress !== null &&
      boardInAddress !== boardId
    ) {
      return;
    }
    const inAddress = url.searchParams.get(CARD_PARAM);
    const current = openKey ?? null;
    const stillOpening =
      awaited.current !== null &&
      inAddress === awaited.current.key &&
      current === awaited.current.openBefore;
    if (stillOpening) {
      return;
    }
    awaited.current = null;
    const cameFromOutside =
      inAddress !== null &&
      inAddress !== synced.current &&
      inAddress !== current;
    if (cameFromOutside) {
      synced.current = inAddress;
      if (openFromAddress(inAddress)) {
        awaited.current = { key: inAddress, openBefore: current };
        return;
      }
    }
    if (current) {
      url.searchParams.set(CARD_PARAM, current);
    } else {
      url.searchParams.delete(CARD_PARAM);
    }
    synced.current = current;
    if (url.href !== window.location.href) {
      window.history.replaceState(
        null,
        '',
        `${url.pathname}${url.search}${url.hash}`,
      );
    }
  }, [ready, openKey, boardId]);
}
