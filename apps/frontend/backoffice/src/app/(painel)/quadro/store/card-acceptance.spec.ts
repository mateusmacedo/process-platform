import type { ApiResult } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';

import type { FakeBoardService } from './board-service-test-kit';
import { idsIn, WORKSPACE_ID } from './command-store-test-kit';
import { acceptCard, type CardFollowUpParams } from './intent-acceptance';
import { loadedBoard, setupScope } from './intent-acceptance-test-kit';
import { cardRevisionKey } from './revision-book';

interface ViewCardParams {
  readonly service: FakeBoardService;
  readonly cardId: string;
}

function viewCard({
  service,
  cardId,
}: ViewCardParams): Promise<ApiResult<CardData>> {
  return service.cards.viewCard({ workspaceId: WORKSPACE_ID, cardId });
}

describe('acceptCard', () => {
  it('anota a revisão do card e põe o card no mesmo lugar, sem criar nada', async () => {
    const { service, scope } = setupScope();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard({ service, cardId: 'k-b' }),
    });

    expect(scope.revisions.of(cardRevisionKey('k-b'))).toBe(1);
    expect(result.ok && result.value.createdId).toBeUndefined();
    expect(result.ok && result.value.followUp).toBeUndefined();
    expect(
      result.ok && idsIn({ board: result.value.apply(board), laneId: 'todo' }),
    ).toEqual(['k-a', 'k-b', 'k-c']);
  });

  it('devolve o id do card criado e o põe no lugar pedido', async () => {
    const { service, scope } = setupScope();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard({ service, cardId: 'k-c' }),
      placement: { kind: 'before', cardId: 'k-a' },
      created: true,
    });

    expect(result.ok && result.value.createdId).toBe('k-c');
    expect(
      result.ok && idsIn({ board: result.value.apply(board), laneId: 'todo' }),
    ).toEqual(['k-c', 'k-a', 'k-b']);
  });

  it('usa o `apply` da intenção no lugar do padrão', async () => {
    const { service, scope } = setupScope();
    const board = await loadedBoard();

    const result = await acceptCard({
      scope,
      sent: viewCard({ service, cardId: 'k-a' }),
      apply: ({ board: current }) => ({ ...current, nextNumber: 42 }),
    });

    expect(result.ok && result.value.apply(board).nextNumber).toBe(42);
  });

  it('decide o que reler com o quadro de antes e o card que voltou', async () => {
    const { service, scope } = setupScope();
    const board = await loadedBoard();
    const followUp = vi.fn(({ card }: CardFollowUpParams) => ({
      cards: [card.id],
    }));

    const result = await acceptCard({
      scope,
      sent: viewCard({ service, cardId: 'k-a' }),
      followUp,
    });

    const next = result.ok ? result.value.followUp?.(board) : undefined;
    expect(next).toEqual({ cards: ['k-a'] });
    expect(followUp).toHaveBeenCalledWith({
      before: board,
      card: expect.objectContaining({ id: 'k-a' }),
    });
  });

  it('repassa a falha sem anotar revisão', async () => {
    const { service, scope } = setupScope();

    const result = await acceptCard({
      scope,
      sent: viewCard({ service, cardId: 'k-9' }),
    });

    expect(result).toMatchObject({ ok: false, error: { status: 404 } });
    expect(scope.revisions.of(cardRevisionKey('k-9'))).toBeUndefined();
  });
});
