import { useEffect, useRef, useState } from 'react';
import type { ApiResult } from '@/shared/api/api-result';

const READ_CONCURRENCY = 4;

export interface CardTitleRequest {
  readonly workspaceId: string;
  readonly cardId: string;
}

export interface CardTitle {
  readonly code: string;
  readonly title: string;
}

/** A leitura de um cartão que o relatório precisa: o `viewCard` do painel encaixa aqui. */
export type CardTitleReader = (
  request: CardTitleRequest,
) => Promise<ApiResult<CardTitle>>;

/** O texto de cada cartão lido; `null` quando a leitura falhou; sem entrada, ainda não foi lido. */
export type CardLabels = ReadonlyMap<string, string | null>;

export interface UseCardTitlesParams {
  readonly workspaceId: string;
  readonly cardIds: readonly string[];
  readonly read: CardTitleReader;
}

interface ReadLabelsParams {
  readonly workspaceId: string;
  readonly cardIds: readonly string[];
  readonly read: CardTitleReader;
  readonly onLabel: (cardId: string, label: string | null) => void;
}

function labelOf(card: CardTitle): string {
  return `${card.code} · ${card.title}`;
}

async function readLabels(params: ReadLabelsParams): Promise<void> {
  const { workspaceId, cardIds, read, onLabel } = params;
  const queue = [...cardIds];

  async function worker(): Promise<void> {
    let cardId = queue.shift();
    while (cardId !== undefined) {
      const result = await read({ workspaceId, cardId });
      onLabel(cardId, result.ok ? labelOf(result.value) : null);
      cardId = queue.shift();
    }
  }

  const workers = Array.from(
    { length: Math.min(READ_CONCURRENCY, queue.length) },
    () => worker(),
  );
  await Promise.all(workers);
}

/**
 * O código e o título dos cartões pedidos, lidos um a um (não há leitura em lote no `board`), no máximo
 * `READ_CONCURRENCY` por vez, e cada cartão só uma vez.
 *
 * WHY: quem chama passa só os cartões da página que a pessoa está vendo, para a tela não fazer uma chamada por
 * execução analisada (até 500).
 */
export function useCardTitles(params: UseCardTitlesParams): CardLabels {
  const { workspaceId, cardIds, read } = params;
  const [labels, setLabels] = useState<CardLabels>(new Map());
  const requested = useRef(new Set<string>());
  const mounted = useRef(false);

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  useEffect(() => {
    const pending = cardIds.filter((cardId) => !requested.current.has(cardId));
    if (pending.length === 0) {
      return;
    }
    for (const cardId of pending) {
      requested.current.add(cardId);
    }
    void readLabels({
      workspaceId,
      cardIds: pending,
      read,
      onLabel: (cardId, label) => {
        if (mounted.current) {
          setLabels((current) => new Map(current).set(cardId, label));
        }
      },
    });
  }, [workspaceId, cardIds, read]);

  return labels;
}
