'use client';

import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import type {
  AbandonReason,
  ClientAction,
} from '@/shared/api/client-event-types';
import {
  MAX_DURATION_MS,
  onPageLeave,
  reportMeasure,
} from '@/shared/api/client-events';

export interface AbandonReportParams {
  readonly action: ClientAction;
  /** O que a pessoa preenche, em dados simples. */
  readonly value: unknown;
  /** O valor sem nada a perder; sem ele, vale o do primeiro desenho. */
  readonly pristine?: unknown;
}

/** O desfecho de cada tentativa, que o formulário informa. */
export interface ActionTracking {
  readonly succeeded: () => void;
  readonly failed: () => void;
  /** Para o formulário que fecha sem desmontar; conta antes de ele limpar o que foi digitado. */
  readonly close: () => void;
}

interface Intention {
  /** Há preenchimento que ainda não virou sucesso. */
  dirty: boolean;
  failed: boolean;
  path: string;
  startedAt: number;
}

/**
 * Conta a ação abandonada: a pessoa mexeu no formulário e ele fechou sem sucesso, porque foi fechado, porque ela
 * navegou, porque a página saiu ou depois de uma tentativa recusada. Nada do que foi digitado sai do navegador.
 */
export function useAbandonReport({
  action,
  value,
  pristine,
}: AbandonReportParams): ActionTracking {
  const [opening] = useState(value);
  const serialized = JSON.stringify(value);
  const reference = JSON.stringify(pristine === undefined ? opening : pristine);
  const intention = useRef<Intention>({
    dirty: false,
    failed: false,
    path: '',
    startedAt: 0,
  });

  useEffect(() => {
    const dirty = serialized !== reference;
    if (dirty && !intention.current.dirty) {
      intention.current.startedAt = performance.now();
    }
    intention.current.dirty = dirty;
  }, [serialized, reference]);

  const report = useCallback(
    (leaving: 'unloaded' | 'unmounted') => {
      const { dirty, failed, path, startedAt } = intention.current;
      if (!dirty) {
        return;
      }
      intention.current.dirty = false;
      const reason = reasonOf({ leaving, failed, path });
      const elapsed = Math.round(performance.now() - startedAt);
      const durationMs = Math.min(elapsed, MAX_DURATION_MS);
      reportMeasure(path, (route) => ({
        kind: 'action_abandoned',
        route,
        action,
        reason,
        durationMs,
      }));
    },
    [action],
  );

  useEffect(() => {
    intention.current.path = window.location.pathname;
    const unsubscribe = onPageLeave(() => report('unloaded'));
    return () => {
      unsubscribe();
      report('unmounted');
    };
  }, [report]);

  return useMemo(
    () => ({
      succeeded: () => {
        intention.current.dirty = false;
        intention.current.failed = false;
      },
      failed: () => {
        intention.current.failed = true;
      },
      close: () => {
        report('unmounted');
        intention.current.failed = false;
      },
    }),
    [report],
  );
}

interface LeavingParams {
  readonly leaving: 'unloaded' | 'unmounted';
  readonly failed: boolean;
  readonly path: string;
}

function reasonOf({ leaving, failed, path }: LeavingParams): AbandonReason {
  if (leaving === 'unloaded') {
    return 'unloaded';
  }
  if (failed) {
    return 'failed';
  }
  return window.location.pathname === path ? 'closed' : 'navigated';
}
