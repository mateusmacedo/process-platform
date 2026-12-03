'use client';

import { useCallback, useEffect, useRef, useState } from 'react';

import { accessErrorMessage } from '@/shared/api/access-api';
import type { ApiResult } from '@/shared/api/api-result';

export type AccessLoad<T> =
  | { readonly status: 'loading' }
  | { readonly status: 'error'; readonly message: string }
  | { readonly status: 'ready'; readonly value: T };

export interface AccessLoadControl<T> {
  readonly state: AccessLoad<T>;
  /** Busca de novo no servidor; a tela continua com o que tinha até a resposta chegar. */
  readonly reload: () => void;
  /** Troca o valor mostrado pelo que o servidor devolveu numa gravação. */
  readonly replace: (value: T) => void;
}

/**
 * Carrega um recurso da administração de acesso e guarda o estado da tela: carregando, erro (com a mensagem pronta)
 * ou pronto. `load` precisa ser estável (`useCallback`), porque a troca dele dispara a leitura de novo.
 *
 * NOTE: só a resposta da leitura mais recente vale; a de uma leitura anterior que chega depois é descartada.
 */
export function useAccessLoad<T>(
  load: () => Promise<ApiResult<T>>,
): AccessLoadControl<T> {
  const [state, setState] = useState<AccessLoad<T>>({ status: 'loading' });
  const latest = useRef(0);

  const reload = useCallback(() => {
    latest.current += 1;
    const reading = latest.current;
    void load().then((result) => {
      if (reading !== latest.current) {
        return;
      }
      if (result.ok) {
        setState({ status: 'ready', value: result.value });
        return;
      }
      setState({ status: 'error', message: accessErrorMessage(result.error) });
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
    setState({ status: 'ready', value });
  }, []);
  return { state, reload, replace };
}
