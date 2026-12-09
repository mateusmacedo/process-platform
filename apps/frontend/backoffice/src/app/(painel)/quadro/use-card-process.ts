import { type RefObject, useEffect, useEffectEvent, useRef } from 'react';

import type { RunAction } from '@/shared/process/engine';
import type { ProcessRun } from '@/shared/process/run';

import type { BoardCommands } from './board-commands';
import type { Announce } from './board-notices';
import type { BoardCard, BoardProcess } from './model/board';
import { stepName } from './model/process-text';

/** Os comandos do quadro que o processo do card usa. */
export type ProcessCommands = Pick<
  BoardCommands,
  'startProcess' | 'advanceProcess' | 'removeProcess' | 'delegateStep'
>;

export interface AdvanceRequest {
  readonly action: RunAction;
  /** O que anunciar ao leitor de tela quando o processo aceitar a ação. */
  readonly announcement: string;
}

export interface DelegateRequest {
  /** Ficha parada na etapa que o card filho vai executar. */
  readonly tokenId: string;
  /** Nome da etapa, para o anúncio. */
  readonly stepLabel: string;
}

/** O que a pessoa faz no processo do card, já com quem age, o anúncio e o foco tratados. */
export interface CardProcessActions {
  /** Inicia o processo no card. Devolve o motivo da recusa, ou `undefined` quando iniciou. */
  readonly start: (process: BoardProcess) => Promise<string | undefined>;
  /** Age numa etapa ou cancela o processo. Devolve o motivo da recusa, ou `undefined` quando o processo aceitou. */
  readonly advance: (request: AdvanceRequest) => Promise<string | undefined>;
  /** Tira do card o processo que já acabou; recebe o nome dele, para o anúncio. */
  readonly remove: (processName: string) => void;
  /** Cria o card filho que vai executar a etapa. */
  readonly delegate: (request: DelegateRequest) => void;
}

export interface UseCardProcessParams {
  readonly card: BoardCard;
  readonly commands: ProcessCommands;
  /** Quem age: o mesmo nome que assina os comentários. */
  readonly by: string;
  /** Diz ao leitor de tela o que mudou, pelo mesmo caminho das outras mudanças do quadro. */
  readonly announce?: Announce;
}

export interface CardProcess {
  readonly actions: CardProcessActions;
  /** A seção do processo, para saber se o foco continua dentro dela. */
  readonly sectionRef: RefObject<HTMLElement | null>;
  /** O título da seção, que recebe o foco quando o controle acionado sai da tela. */
  readonly headingRef: RefObject<HTMLHeadingElement | null>;
  readonly focusHeading: () => void;
}

function endAnnouncement(ended: ProcessRun): string {
  const outcome = ended.outcome?.label;
  return outcome
    ? `Processo ${ended.name} concluído: ${outcome}.`
    : `Processo ${ended.name} concluído.`;
}

interface ProcessEndNoticeParams {
  readonly run: ProcessRun | undefined;
  readonly announce?: Announce;
}

interface ProcessEndNotice {
  /** Guarda o aviso do fim enquanto a ação espera a resposta. */
  readonly hold: () => void;
  /** Solta o aviso guardado, que só sai quando a ação foi aceita. */
  readonly release: (accepted: boolean) => void;
}

/**
 * Anuncia o fim do processo, que termina sozinho quando a última etapa é resolvida: quem ouve precisa saber que ele
 * acabou.
 *
 * WHY: no quadro do serviço, a tela mostra o processo encerrado antes de a resposta chegar, e o anúncio da ação
 * aceita, que vem com a resposta, apagava o do fim; enquanto a ação espera, o aviso do fim fica guardado e sai depois.
 */
function useProcessEndNotice(params: ProcessEndNoticeParams): ProcessEndNotice {
  const { run, announce } = params;
  const lastStatus = useRef(run?.status);
  const holding = useRef(false);
  const held = useRef<ProcessRun | undefined>(undefined);
  const announceEnd = useEffectEvent((ended: ProcessRun) => {
    if (holding.current) {
      held.current = ended;
      return;
    }
    announce?.(endAnnouncement(ended));
  });

  useEffect(() => {
    const before = lastStatus.current;
    lastStatus.current = run?.status;
    if (run && before === 'running' && run.status === 'completed') {
      announceEnd(run);
    }
  }, [run]);

  return {
    hold() {
      holding.current = true;
    },
    release(accepted) {
      holding.current = false;
      const ended = held.current;
      held.current = undefined;
      if (accepted && ended) {
        announce?.(endAnnouncement(ended));
      }
    },
  };
}

interface FocusAfterRemovalParams {
  readonly run: ProcessRun | undefined;
  readonly sectionRef: RefObject<HTMLElement | null>;
  readonly focusHeading: () => void;
}

/**
 * Devolve como marcar a remoção pedida: quando o processo sai do card, o foco que estava no botão de remover vai para o
 * título da seção.
 *
 * WHY: no quadro do serviço, a remoção chega à tela depois do desenho em que a ação foi aceita; conferir o foco só
 * naquele desenho, com o botão ainda na tela, deixava o foco cair no corpo da página quando o botão saía.
 */
function useFocusAfterRemoval(params: FocusAfterRemovalParams): () => void {
  const { run, sectionRef, focusHeading } = params;
  const removing = useRef(false);
  const restoreFocus = useEffectEvent(() => {
    if (!sectionRef.current?.contains(document.activeElement)) {
      focusHeading();
    }
  });

  useEffect(() => {
    if (!removing.current) {
      return;
    }
    removing.current = false;
    if (run === undefined) {
      restoreFocus();
    }
  }, [run]);

  return () => {
    removing.current = true;
  };
}

/** O envio da ação e o aviso para quem usa leitor de tela quando ela é aceita. */
interface AttemptParams {
  readonly send: () => Promise<string | undefined>;
  readonly announcement: string;
}

interface AttemptActionParams extends AttemptParams {
  readonly acted: RefObject<boolean>;
  readonly endNotice: ProcessEndNotice;
  readonly accepted: (announcement: string) => void;
}

// WHY: o quadro do navegador muda a tela antes de a resposta chegar; marcar a ação antes deixa o foco ir para o
// título no mesmo desenho em que o botão acionado sai da tela.
async function attemptAction(
  params: AttemptActionParams,
): Promise<string | undefined> {
  const { send, announcement, acted, endNotice, accepted } = params;
  acted.current = true;
  endNotice.hold();
  const refusal = await send();
  if (refusal === undefined) {
    accepted(announcement);
  } else {
    acted.current = false;
  }
  endNotice.release(refusal === undefined);
  return refusal;
}

/**
 * Liga a seção do processo aos comandos do quadro: cada ação leva quem agiu, é anunciada ao leitor de tela e, quando o
 * botão acionado sai da tela (a etapa foi resolvida, o processo começou ou saiu do card), o foco vai para o título da
 * seção, em vez de se perder.
 *
 * NOTE: `acted` marca que uma ação acabou de ser aceita: depois de a tela mudar, o foco precisa ser conferido.
 */
export function useCardProcess(params: UseCardProcessParams): CardProcess {
  const { card, commands, by, announce } = params;
  const cardId = card.id;
  const sectionRef = useRef<HTMLElement>(null);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const acted = useRef(false);

  function focusHeading() {
    headingRef.current?.focus();
  }

  useEffect(() => {
    if (!acted.current) {
      return;
    }
    acted.current = false;
    if (!sectionRef.current?.contains(document.activeElement)) {
      focusHeading();
    }
  });

  const run = card.process;
  const markRemoving = useFocusAfterRemoval({ run, sectionRef, focusHeading });
  const endNotice = useProcessEndNotice({ run, announce });

  function accepted(announcement: string) {
    acted.current = true;
    announce?.(announcement);
  }

  function attempt({
    send,
    announcement,
  }: AttemptParams): Promise<string | undefined> {
    return attemptAction({ send, announcement, acted, endNotice, accepted });
  }

  return {
    sectionRef,
    headingRef,
    focusHeading,
    actions: {
      start: (process) =>
        attempt({
          send: () => commands.startProcess({ cardId, process, by }),
          announcement: `Processo ${process.name} iniciado no card ${card.title}.`,
        }),
      advance: ({ action, announcement }) =>
        attempt({
          send: () => commands.advanceProcess({ cardId, action, by }),
          announcement,
        }),
      remove(processName) {
        markRemoving();
        commands.removeProcess(cardId);
        accepted(`Processo ${processName} removido do card.`);
      },
      delegate(request) {
        const { tokenId, stepLabel } = request;
        acted.current = true;
        void commands.delegateStep({ cardId, tokenId, by }).then((childId) => {
          if (childId === undefined) {
            acted.current = false;
            return;
          }
          accepted(`Card filho criado para a etapa ${stepName(stepLabel)}.`);
        });
      },
    },
  };
}
