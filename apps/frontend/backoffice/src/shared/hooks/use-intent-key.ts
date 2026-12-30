'use client';

import { useState } from 'react';

/** A chave de uma ação confirmada: `current` a cada envio e `renew` só depois do sucesso. */
export interface IntentKey {
  readonly current: () => string;
  readonly renew: () => void;
}

/** A mesma regra para quem não é componente: o conteúdo entra em cada envio. */
export interface IntentKeys {
  readonly current: (content: unknown) => string;
  readonly renew: () => void;
}

interface IssuedKey {
  readonly content: string;
  readonly key: string;
}

export function createIntentKeys(): IntentKeys {
  let issued: IssuedKey | null = null;
  return {
    current: (content) => {
      const serialized = JSON.stringify(content);
      if (issued?.content !== serialized) {
        issued = { content: serialized, key: crypto.randomUUID() };
      }
      return issued.key;
    },
    renew: () => {
      issued = null;
    },
  };
}

/**
 * A chave de idempotência de uma ação. A nova tentativa do mesmo conteúdo leva a mesma chave; conteúdo diferente ou
 * sucesso levam outra. O `content` é o que vai no pedido, com o alvo.
 *
 * WHY: a chave nasce no envio e fica guardada entre os desenhos, para dois cliques antes do próximo saírem com a mesma,
 * e para desfazer uma edição antes de reenviar não trocar a chave de um pedido que talvez já tenha sido gravado.
 */
export function useIntentKey(content: unknown): IntentKey {
  const [keys] = useState(createIntentKeys);
  return {
    current: () => keys.current(content),
    renew: keys.renew,
  };
}
