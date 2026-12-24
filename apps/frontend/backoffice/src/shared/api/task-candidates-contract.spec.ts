import { ANY_MEMBER, toTaskOwnership } from './task-candidates-contract';

describe('toTaskOwnership', () => {
  it('lê cada tipo de candidato, na ordem do serviço, e se quem pede responde', () => {
    const candidates = [
      { kind: 'group', id: 'g-1' },
      { kind: 'person', id: 'p-1' },
      { kind: 'position', id: 'g-2' },
      { kind: 'role', id: 'r-1' },
      { kind: 'unit', id: 'g-3' },
    ];

    expect(toTaskOwnership({ candidates, eligible: false })).toEqual({
      candidates,
      eligible: false,
    });
  });

  it('lê qualquer membro sem o id', () => {
    const ownership = toTaskOwnership({
      candidates: [{ kind: 'anyone' }],
      eligible: true,
    });

    expect(ownership?.candidates).toEqual([ANY_MEMBER]);
  });

  it.each([
    ['um candidato que não é objeto', { candidates: ['r-1'], eligible: true }],
    [
      'um tipo que o painel não conhece',
      { candidates: [{ kind: 'team', id: 't-1' }], eligible: true },
    ],
    [
      'um grupo sem id',
      { candidates: [{ kind: 'group', id: null }], eligible: true },
    ],
    ['candidatos ausentes', { eligible: true }],
    ['eligible ausente', { candidates: [{ kind: 'anyone', id: null }] }],
  ])('recusa %s', (_name, body) => {
    expect(toTaskOwnership(body)).toBeNull();
  });
});
