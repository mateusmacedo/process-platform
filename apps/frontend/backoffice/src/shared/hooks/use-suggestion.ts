'use client';

import { useEffect, useEffectEvent, useMemo, useRef, useState } from 'react';
import type { ApiError } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type { SuggestionRequest } from '@/shared/api/assistance-contract';
import {
  assistanceErrorMessage,
  isAssistanceDisabled,
  suggestionFailureMessage,
} from '@/shared/api/assistance-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';

import {
  type Following,
  type FollowTarget,
  newFollowing,
  readInTurn,
  useLiveReads,
} from './suggestion-reading';
import { useReveal } from './suggestion-reveal';
import {
  type AnnouncedState,
  announcementOf,
  NOTHING_TRACKED,
  phaseLabelOf,
  phaseOf,
  type Tracked,
} from './suggestion-tracking';
import { useAnnouncement } from './use-announcement';
import { createIntentKeys } from './use-intent-key';

export interface UseSuggestionParams {
  readonly workspaceId: string | undefined;
  readonly api?: AssistanceApi;
}

type Verb = 'cancel' | 'stop';

/** Recebe a chave antes de o pedido sair, para quem precisa reencontrá-lo se a resposta se perder. */
type KeyListener = (idempotencyKey: string) => void;

interface TrackingParams {
  readonly api: AssistanceApi;
  readonly workspaceId: string | undefined;
}

/** O pedido acompanhado: o que se sabe dele, como começar, ler e esquecer. */
function useTracking({ api, workspaceId }: TrackingParams) {
  const [tracked, setTracked] = useState<Tracked>(NOTHING_TRACKED);
  const [heldSince, setHeldSince] = useState<number | null>(null);
  const paused = heldSince !== null;
  const following = useRef<Following | null>(null);
  const generation = useRef(0);
  const sending = useRef(false);

  const forget = () => {
    generation.current += 1;
    following.current = null;
    sending.current = false;
    setHeldSince(null);
    setTracked(NOTHING_TRACKED);
  };

  const end = (error: ApiError) => {
    forget();
    setTracked({
      ...NOTHING_TRACKED,
      errorMessage: assistanceErrorMessage(error),
    });
  };

  const read = () => readInTurn({ api, following, setTracked, end });

  const follow = (target: FollowTarget) => {
    following.current = newFollowing(target);
    setHeldSince(null);
    setTracked({ ...NOTHING_TRACKED, id: target.id, status: 'pending' });
    return read();
  };

  const discard = () => {
    following.current = null;
    setTracked((before) => ({ ...before, status: 'cancelled', parts: [] }));
  };

  const retry = () => {
    if (following.current !== null) {
      following.current.startedAt = Date.now();
      setTracked((before) => ({ ...before, stalled: false }));
    }
    return read();
  };

  useLiveReads({ workspaceId, following, tracked, setTracked, read });
  useReveal({ tracked, paused, setTracked });

  const reset = useEffectEvent(forget);
  useEffect(() => () => reset(), []);

  return {
    tracked,
    setTracked,
    paused,
    heldSince,
    setHeldSince,
    discard,
    following,
    generation,
    sending,
    read,
    forget,
    end,
    follow,
    retry,
  };
}

interface CommandsParams {
  readonly api: AssistanceApi;
  readonly workspaceId: string | undefined;
  readonly tracking: ReturnType<typeof useTracking>;
}

/**
 * Os pedidos de escrita, cada um com a chave de idempotência do seu conteúdo.
 *
 * WHY: o pedido que o serviço já concluiu não vira `cancelled` lá; quem cancela com partes ainda na fila não quer
 * vê-las, e por isso o painel as descarta.
 */
function useCommands({ api, workspaceId, tracking }: CommandsParams) {
  const [requestKeys] = useState(createIntentKeys);
  const [actionKeys] = useState(createIntentKeys);
  const { following, generation, sending, setTracked } = tracking;

  const request = async (asked: SuggestionRequest, onSending?: KeyListener) => {
    if (workspaceId === undefined || sending.current) {
      return;
    }
    tracking.forget();
    sending.current = true;
    const mine = generation.current;
    setTracked({ ...NOTHING_TRACKED, sending: true });
    const content = JSON.stringify({ workspaceId, asked });
    const idempotencyKey = requestKeys.current(content);
    onSending?.(idempotencyKey);
    const result = await api.requestSuggestion({
      workspaceId,
      request: asked,
      idempotencyKey,
    });
    if (mine !== generation.current) {
      return;
    }
    sending.current = false;
    if (!result.ok) {
      const errorMessage = assistanceErrorMessage(result.error);
      setTracked({ ...NOTHING_TRACKED, errorMessage });
      return;
    }
    requestKeys.renew();
    await tracking.follow({ id: result.value.id, workspaceId });
  };

  const send = async (verb: Verb) => {
    const current = following.current;
    if (current === null) {
      return;
    }
    const command = {
      workspaceId: current.workspaceId,
      suggestionId: current.id,
      idempotencyKey: actionKeys.current([verb, current.id]),
    };
    const result =
      verb === 'cancel'
        ? await api.cancelSuggestion(command)
        : await api.stopSuggestion(command);
    if (following.current !== current) {
      return;
    }
    if (!result.ok && isAssistanceDisabled(result.error)) {
      tracking.end(result.error);
      return;
    }
    if (!result.ok) {
      const errorMessage = assistanceErrorMessage(result.error);
      setTracked((before) => ({ ...before, errorMessage }));
      return;
    }
    if (verb === 'cancel' && result.value.status !== 'cancelled') {
      tracking.discard();
      return;
    }
    await tracking.read();
  };

  return { request, send };
}

/**
 * Anuncia uma vez cada mudança de etapa ou lote de partes. A contagem é a do que chegou, para uma releitura com vinte
 * partes não virar vinte avisos, e fica parada na pausa.
 */
function useSuggestionAnnouncement(state: AnnouncedState) {
  const { label, count } = state;
  const announced = useRef<AnnouncedState>({ label: '', count: 0 });
  const { announcement, announce } = useAnnouncement();
  const speak = useEffectEvent((after: AnnouncedState) => {
    const text = announcementOf({ before: announced.current, after });
    announced.current = after;
    if (text !== null && text !== '') {
      announce(text);
    }
  });
  useEffect(() => {
    speak({ label, count });
  }, [label, count]);
  return announcement;
}

/**
 * Pede uma sugestão e a acompanha: o aviso do canal de tempo real dispara a leitura, e a releitura com espera
 * crescente vale enquanto o canal não está aberto. As partes aparecem uma a uma, em ordem, e o desfecho só depois da
 * última. Sair da tela encerra o acompanhamento, e não o pedido no servidor. Quem troca de espaço remonta a tela.
 */
export function useSuggestion(params: UseSuggestionParams) {
  const { workspaceId } = params;
  const panelApi = usePanelApi();
  const api = params.api ?? panelApi.assistance;
  const tracking = useTracking({ api, workspaceId });
  const commands = useCommands({ api, workspaceId, tracking });
  const { tracked, paused, heldSince, setHeldSince } = tracking;
  const phase = phaseOf(tracked);
  const phaseLabel = phaseLabelOf(tracked);
  const parts = useMemo(
    () => tracked.parts.slice(0, tracked.shown),
    [tracked.parts, tracked.shown],
  );
  const finished = phase === tracked.status;
  const announcement = useSuggestionAnnouncement({
    label: phaseLabel,
    count: heldSince ?? tracked.parts.length,
  });

  return {
    phase,
    phaseLabel,
    suggestionId: tracked.id,
    parts,
    heldCount: paused ? tracked.parts.length - parts.length : 0,
    paused,
    partial: finished && tracked.partial,
    testAnswer: tracked.testAnswer,
    stalled: tracked.stalled,
    errorMessage: tracked.errorMessage,
    failureMessage:
      phase === 'failed'
        ? suggestionFailureMessage(tracked.failure)
        : undefined,
    announcement,
    request: commands.request,
    resume: (id: string) =>
      workspaceId === undefined
        ? Promise.resolve()
        : tracking.follow({ id, workspaceId }),
    retry: tracking.retry,
    cancel: () => commands.send('cancel'),
    stop: () => commands.send('stop'),
    pause: () => setHeldSince(tracked.parts.length),
    unpause: () => setHeldSince(null),
    reset: tracking.forget,
    end: tracking.end,
  };
}
