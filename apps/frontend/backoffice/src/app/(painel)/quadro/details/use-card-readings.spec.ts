import { renderHook } from '@testing-library/react';

import type { BoardCard } from '../model/board';
import {
  useBoardPeople,
  useCardActivity,
  useCardAttachments,
  useCardComments,
  useCardRelations,
} from './use-card-readings';

const card: BoardCard = {
  id: 'a',
  title: 'Contrato',
  comments: [{ id: 'c-1', at: '2026-12-01', author: 'Ana', text: 'Oi' }],
  relations: [
    {
      boardId: 'b-2',
      boardName: 'Compras',
      cardId: 'x',
      key: 'CMP-1',
      title: 'Notebooks',
    },
  ],
};

describe('leituras do card fora do quadro do serviço', () => {
  it('não mostra comentários, anexos, histórico, relações nem pessoas, mesmo com o que o card traz', () => {
    const comments = renderHook(() => useCardComments(card)).result.current;
    const attachments = renderHook(() => useCardAttachments(card)).result
      .current;
    const activity = renderHook(() => useCardActivity(card)).result.current;
    const relations = renderHook(() => useCardRelations(card)).result.current;
    const people = renderHook(() => useBoardPeople()).result.current;

    expect(comments.comments).toEqual([]);
    expect(comments.canRemove(card.comments?.[0] as never)).toBe(false);
    expect(comments.pages).toBeUndefined();
    expect(attachments).toEqual({ attachments: [], count: 0 });
    expect(activity).toEqual({ lines: [] });
    expect(relations).toEqual({ relations: [] });
    expect(people).toEqual([]);
  });
});
