import { mergeIntents } from './intent-merge';

describe('mergeIntents', () => {
  it('junta duas edições seguidas do mesmo card, valendo o que a segunda traz', () => {
    const merged = mergeIntents({
      earlier: {
        kind: 'edit-card',
        cardId: 'x',
        title: 'Con',
        description: 'Antes',
        fields: { nota: 'NF-1', valor: 10 },
      },
      later: {
        kind: 'edit-card',
        cardId: 'x',
        title: 'Contrato',
        fields: { valor: null },
      },
    });

    expect(merged).toEqual({
      kind: 'edit-card',
      cardId: 'x',
      title: 'Contrato',
      description: 'Antes',
      fields: { nota: 'NF-1', valor: null },
    });
  });

  it('guarda a descrição tirada e os campos de só uma das edições', () => {
    expect(
      mergeIntents({
        earlier: { kind: 'edit-card', cardId: 'x', fields: { nota: 'NF-1' } },
        later: { kind: 'edit-card', cardId: 'x', description: null },
      }),
    ).toEqual({
      kind: 'edit-card',
      cardId: 'x',
      title: undefined,
      description: null,
      fields: { nota: 'NF-1' },
    });
    expect(
      mergeIntents({
        earlier: { kind: 'edit-card', cardId: 'x', title: 'A' },
        later: { kind: 'edit-card', cardId: 'x', fields: { nota: 'NF-2' } },
      }),
    ).toEqual({
      kind: 'edit-card',
      cardId: 'x',
      title: 'A',
      description: undefined,
      fields: { nota: 'NF-2' },
    });
  });

  it('não junta edições de cards diferentes nem outra intenção', () => {
    expect(
      mergeIntents({
        earlier: { kind: 'edit-card', cardId: 'x', title: 'A' },
        later: { kind: 'edit-card', cardId: 'y', title: 'B' },
      }),
    ).toBeNull();
    expect(
      mergeIntents({
        earlier: { kind: 'add-comment', cardId: 'x', text: 'Oi' },
        later: { kind: 'edit-card', cardId: 'x', title: 'B' },
      }),
    ).toBeNull();
  });
});
