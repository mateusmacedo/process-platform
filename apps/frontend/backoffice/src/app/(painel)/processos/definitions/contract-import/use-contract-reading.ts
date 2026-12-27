'use client';

import { useRef, useState } from 'react';

import { type ApiResult, failed } from '@/shared/api/api-result';
import type { ContractReading } from '@/shared/api/contract-reading-contract';

import { type ReadingFailure, readingFailure } from './reading-failure';

export type ReadingState<T> =
  | { readonly status: 'idle' }
  | { readonly status: 'reading' }
  | ({ readonly status: 'failed' } & ReadingFailure)
  | { readonly status: 'ready'; readonly value: T };

/** Uma etapa da importação: o pedido ao serviço e o que fazer com a resposta. */
export interface ReadingTask<T> {
  /** As chamadas da etapa; na primeira recusa, a etapa para. */
  readonly send: () => Promise<ApiResult<T>>;
}

export function unexpectedAnswer() {
  return failed({ kind: 'unexpected' });
}

/** O estado de uma leitura, que descarta a resposta de um pedido já abandonado. */
export function useContractReading<T = ContractReading>() {
  const [state, setState] = useState<ReadingState<T>>({ status: 'idle' });
  const latest = useRef(0);
  const task = useRef<ReadingTask<T> | null>(null);

  async function run(next: ReadingTask<T>): Promise<T | null> {
    latest.current += 1;
    const attempt = latest.current;
    task.current = next;
    setState({ status: 'reading' });
    const result = await next.send();
    if (attempt !== latest.current) {
      return null;
    }
    if (!result.ok) {
      setState({ status: 'failed', ...readingFailure(result.error) });
      return null;
    }
    setState({ status: 'ready', value: result.value });
    return result.value;
  }

  function reset() {
    latest.current += 1;
    setState({ status: 'idle' });
  }

  function refuse(message: string) {
    latest.current += 1;
    setState({ status: 'failed', message, retryable: false });
  }

  return { state, run, reset, refuse, last: () => task.current };
}
