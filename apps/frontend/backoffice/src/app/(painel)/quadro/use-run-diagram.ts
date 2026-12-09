import { type MouseEvent, useRef, useState } from 'react';

import { runViewRef } from '@/shared/process/run-view-store';

import type { BoardCard } from './model/board';
import { DEFAULT_BOARD_ID } from './model/workspace';
import { readRequestedBoard } from './use-board-address';
import { useProcessBoard } from './use-process-board';

// NOTE: o endereço da página do diagrama e o parâmetro dela são repetidos aqui porque o quadro não importa nada de
// `processos`; quem define os dois é a página do diagrama.
const RUN_PAGE = '/processos/execucao';
const REF_PARAM = 'ref';

export const RUN_NOT_SAVED =
  'O diagrama não abriu porque o quadro ainda não foi gravado no servidor. O aviso acima do quadro diz o motivo.';

/** O clique com tecla modificadora abre o endereço em outra aba ou janela, e esta página continua onde está. */
function opensElsewhere(event: MouseEvent<HTMLAnchorElement>): boolean {
  return event.ctrlKey || event.metaKey || event.shiftKey;
}

export interface UseRunDiagramParams {
  /** Card dono da execução. */
  readonly card: BoardCard;
}

export interface RunDiagram {
  /** Endereço da página do diagrama desta execução. */
  readonly href: string;
  /** O quadro está sendo gravado no servidor, e o diagrama abre quando a gravação terminar. */
  readonly waiting: boolean;
  /** Por que o diagrama não abriu, em uma frase para a tela. */
  readonly failure: string | undefined;
  readonly onClick: (event: MouseEvent<HTMLAnchorElement>) => void;
  /** Clique do meio, que abre o endereço em outra aba sem passar por `onClick`. */
  readonly onAuxClick: () => void;
}

/**
 * O link "Ver diagrama" de uma execução. A página do diagrama lê a situação da execução no servidor: o link espera a
 * gravação pendente do quadro terminar e só segue quando ela deu certo, para o diagrama não mostrar a etapa anterior.
 *
 * NOTE: `flushing` marca que a gravação pedida por um clique ainda não terminou.
 *
 * NOTE: `cleared` marca que a gravação terminou bem: o próximo clique, feito por aqui mesmo, é o que segue para o
 * diagrama.
 *
 * NOTE: o quadro aberto está no endereço da página (`?quadro=<id>`); o painel do card só existe depois de montar no
 * navegador, então o endereço já está lá quando o link é desenhado.
 *
 * NOTE: a outra aba abre sem esperar; o envio já sai, para a situação chegar ao servidor o quanto antes.
 *
 * WHY: o link só pode seguir depois da resposta do servidor, que chega fora do clique; por isso o clique é segurado e
 * refeito quando a gravação termina.
 *
 * NOTE: o diagrama mostraria a situação antiga. O motivo e as saídas estão no aviso de gravação do quadro;
 * `RUN_NOT_SAVED` diz só por que o link não abriu.
 *
 * NOTE: quem fechou o card enquanto esperava desistiu do diagrama; o link já não está na tela.
 */
export function useRunDiagram(params: UseRunDiagramParams): RunDiagram {
  const { card } = params;
  const { flush } = useProcessBoard();
  const [waiting, setWaiting] = useState(false);
  const [failure, setFailure] = useState<string>();
  const flushing = useRef(false);
  const cleared = useRef(false);

  const boardId = readRequestedBoard() ?? DEFAULT_BOARD_ID;
  const ref = runViewRef({ boardId, cardId: card.id });
  const query = new URLSearchParams({ [REF_PARAM]: ref });

  function onClick(event: MouseEvent<HTMLAnchorElement>) {
    if (cleared.current) {
      cleared.current = false;
      return;
    }
    if (flush === undefined) {
      setFailure(undefined);
      return;
    }
    if (opensElsewhere(event)) {
      void flush();
      return;
    }
    event.preventDefault();
    if (flushing.current) {
      return;
    }
    flushing.current = true;
    setWaiting(true);
    setFailure(undefined);
    const link = event.currentTarget;
    void flush().then((status) => {
      flushing.current = false;
      setWaiting(false);
      if (status.kind !== 'saved') {
        setFailure(RUN_NOT_SAVED);
        return;
      }
      if (link.isConnected) {
        cleared.current = true;
        link.click();
      }
    });
  }

  function onAuxClick() {
    void flush?.();
  }

  return {
    href: `${RUN_PAGE}?${query.toString()}`,
    waiting,
    failure,
    onClick,
    onAuxClick,
  };
}
