'use client';

import { useCallback, useEffect, useRef, useState } from 'react';

import { accessErrorMessage } from '@/shared/api/access-api';
import type { ApiResult } from '@/shared/api/api-result';

export interface KeptLoad<T> {
  /** O último valor lido; `null` até a primeira leitura dar certo. */
  readonly value: T | null;
  /** O motivo da última leitura que falhou; `null` depois de uma que deu certo. */
  readonly failure: string | null;
  readonly reload: () => void;
  readonly replace: (value: T) => void;
}

interface Reading<T> {
  readonly value: T | null;
  readonly failure: string | null;
}

/**
 * Como `useAccessLoad`, mas a releitura que falha não apaga o que já estava na tela: um formulário aberto sobre o valor
 * não desmonta e não perde o que foi digitado. `load` precisa ser estável (`useCallback`).
 */
export function useKeptLoad<T>(load: () => Promise<ApiResult<T>>): KeptLoad<T> {
  const [reading, setReading] = useState<Reading<T>>({
    value: null,
    failure: null,
  });
  const latest = useRef(0);

  const reload = useCallback(() => {
    latest.current += 1;
    const current = latest.current;
    void load().then((result) => {
      if (current !== latest.current) {
        return;
      }
      if (result.ok) {
        setReading({ value: result.value, failure: null });
        return;
      }
      const failure = accessErrorMessage(result.error);
      setReading((previous) => ({ value: previous.value, failure }));
    });
  }, [load]);

  useEffect(() => {
    reload();
    return () => {
      latest.current += 1;
    };
  }, [reload]);

  const replace = useCallback((value: T) => {
    latest.current += 1;
    setReading({ value, failure: null });
  }, []);

  return { ...reading, reload, replace };
}
