import { renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { failed, succeeded } from '@/shared/api/api-result';
import type { CardTitleRequest } from './use-card-titles';
import { useCardTitles } from './use-card-titles';

const FAILING_READ = async () => failed({ kind: 'unexpected' as const });

function cardNamedAfterItsId(request: CardTitleRequest) {
  return succeeded({ code: request.cardId.toUpperCase(), title: 'Pedido' });
}

describe('useCardTitles', () => {
  it('monta o texto de cada cartão com o código e o título lidos', async () => {
    const read = vi.fn(async (request: CardTitleRequest) =>
      cardNamedAfterItsId(request),
    );
    const cardIds = ['card-1', 'card-2'];

    const { result } = renderHook(() =>
      useCardTitles({ workspaceId: 'ws-1', cardIds, read }),
    );

    await waitFor(() => expect(result.current.size).toBe(2));
    expect(result.current.get('card-1')).toBe('CARD-1 · Pedido');
    expect(result.current.get('card-2')).toBe('CARD-2 · Pedido');
    expect(read).toHaveBeenCalledWith({
      workspaceId: 'ws-1',
      cardId: 'card-1',
    });
  });

  it('guarda null quando a leitura de um cartão falha', async () => {
    const cardIds = ['card-1'];

    const { result } = renderHook(() =>
      useCardTitles({ workspaceId: 'ws-1', cardIds, read: FAILING_READ }),
    );

    await waitFor(() => expect(result.current.has('card-1')).toBe(true));
    expect(result.current.get('card-1')).toBeNull();
  });

  it('não lê de novo um cartão que já foi pedido', async () => {
    const read = vi.fn(async (request: CardTitleRequest) =>
      cardNamedAfterItsId(request),
    );
    const first = ['card-1'];
    const { result, rerender } = renderHook(
      ({ cardIds }) => useCardTitles({ workspaceId: 'ws-1', cardIds, read }),
      { initialProps: { cardIds: first } },
    );
    await waitFor(() => expect(result.current.size).toBe(1));

    rerender({ cardIds: ['card-1', 'card-2'] });

    await waitFor(() => expect(result.current.size).toBe(2));
    expect(read).toHaveBeenCalledTimes(2);
  });

  it('lê no máximo quatro cartões ao mesmo tempo', async () => {
    let active = 0;
    let highest = 0;
    const read = async (request: CardTitleRequest) => {
      active += 1;
      highest = Math.max(highest, active);
      await new Promise((resolve) => setTimeout(resolve, 5));
      active -= 1;
      return cardNamedAfterItsId(request);
    };
    const cardIds = Array.from({ length: 12 }, (_, index) => `card-${index}`);

    const { result } = renderHook(() =>
      useCardTitles({ workspaceId: 'ws-1', cardIds, read }),
    );

    await waitFor(() => expect(result.current.size).toBe(12));
    expect(highest).toBe(4);
  });
});
