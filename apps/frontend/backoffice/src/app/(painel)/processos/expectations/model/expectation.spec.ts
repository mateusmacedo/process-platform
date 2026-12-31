import {
  type CaseOutcome,
  changedRows,
  isStale,
  verdictOf,
} from './expectation';

const HIGH = { kind: 'branch', branchId: 'alto' } as const;
const NORMAL = { kind: 'branch', branchId: 'normal' } as const;
const REFUSED = {
  kind: 'refused',
  messages: ['Valor é obrigatório.'],
} as const;

describe('verdictOf', () => {
  it.each([
    ['ramo igual', HIGH, HIGH],
    ['pessoa', { kind: 'person' }, { kind: 'person' }],
    ['recusa esperada', { kind: 'refused' }, REFUSED],
  ] as const)('é "como esperado": %s', (_name, expected, outcome) => {
    expect(verdictOf({ expected, outcome })).toBe('as-expected');
  });

  it.each([
    ['outro ramo', HIGH, NORMAL],
    ['linha recusada', HIGH, REFUSED],
    ['teto de chamadas', HIGH, { kind: 'limit' }],
  ] as const)('é divergência: %s', (_name, expected, outcome) => {
    expect(verdictOf({ expected, outcome })).toBe('divergence');
  });

  it('não conta como certo quando ninguém escolheu o esperado', () => {
    expect(verdictOf({ expected: null, outcome: HIGH })).toBe('no-expectation');
  });
});

describe('changedRows', () => {
  it('devolve só as linhas cujo percurso mudou', () => {
    const before = new Map<string, CaseOutcome>([
      ['a', HIGH],
      ['b', NORMAL],
    ]);
    const after = new Map([
      ['a', HIGH],
      ['b', HIGH],
    ]);

    expect(changedRows({ before, after })).toEqual(['b']);
  });
});

describe('isStale', () => {
  const measured = { editorChange: 3, levelKey: '' };

  it('vale enquanto o desenho e o nível são os mesmos', () => {
    expect(isStale({ measured, current: { ...measured } })).toBe(false);
  });

  it.each([
    ['editar, desfazer ou arrastar', { editorChange: 5, levelKey: '' }],
    ['mudar de nível', { editorChange: 3, levelKey: 'sub' }],
  ])('fica desatualizado ao %s', (_name, current) => {
    expect(isStale({ measured, current })).toBe(true);
  });
});
