'use client';

import { useRef } from 'react';

/** A chave de uma ação confirmada: `current` a cada envio e `renew` só depois do sucesso. */
export interface IntentKey {
  readonly current: () => string;
  readonly renew: () => void;
}

interface IssuedKey {
  readonly content: string;
  readonly key: string;
}

/**
 * A chave de idempotência de uma ação. A nova tentativa do mesmo conteúdo leva a mesma chave; conteúdo diferente ou
 * sucesso levam outra. O `content` é o que vai no pedido, com o alvo.
 *
 * WHY: a chave nasce no envio e fica num `ref`, para dois cliques antes do próximo desenho saírem com a mesma, e para
 * desfazer uma edição antes de reenviar não trocar a chave de um pedido que talvez já tenha sido gravado.
 */
export function useIntentKey(content: unknown): IntentKey {
  const issued = useRef<IssuedKey | null>(null);
  const serialized = JSON.stringify(content);
  return {
    current: () => {
      if (issued.current?.content !== serialized) {
        issued.current = { content: serialized, key: crypto.randomUUID() };
      }
      return issued.current.key;
    },
    renew: () => {
      issued.current = null;
    },
  };
}
