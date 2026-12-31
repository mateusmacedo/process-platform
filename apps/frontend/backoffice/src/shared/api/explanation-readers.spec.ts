import { toPathExplanation } from './explanation-readers';

const EMPTY = {
  cardId: 'c-1',
  generatedAt: '2026-12-31T12:00:00Z',
  statements: [],
  limitations: [],
  linkedRuns: [],
  unreadable: [],
  actions: [],
};

const STATEMENT = { kind: 'decision', references: [] };

function firstStatement(fields: object) {
  const read = toPathExplanation({
    ...EMPTY,
    statements: [{ ...STATEMENT, ...fields }],
  });
  return read?.statements[0];
}

describe('toPathExplanation: recusas', () => {
  it.each([
    ['sem o cartão', { cardId: '' }],
    ['sem o instante', { generatedAt: undefined }],
    ['com afirmações fora de lista', { statements: {} }],
    ['com afirmação que não é objeto', { statements: ['x'] }],
    ['sem referências', { statements: [{ kind: 'decision' }] }],
    [
      'com referência sem id',
      { statements: [{ ...STATEMENT, references: [{ kind: 'run' }] }] },
    ],
    [
      'com referência de tipo desconhecido',
      {
        statements: [{ ...STATEMENT, references: [{ kind: 'x', id: '1' }] }],
      },
    ],
    [
      'com dado sem a chave',
      { statements: [{ ...STATEMENT, data: [{ step: 'pedido' }] }] },
    ],
    [
      'com saída tomada que não é texto',
      { statements: [{ ...STATEMENT, takenExits: [1] }] },
    ],
    ['com limitação sem texto', { limitations: [{ code: 'x' }] }],
    ['com execução ligada sem id', { linkedRuns: [{ kind: 'child' }] }],
    ['com execução ligada que não é objeto', { linkedRuns: [null] }],
    [
      'com execução ligada de tipo desconhecido',
      { linkedRuns: [{ kind: 'irmã', runId: 'run-2' }] },
    ],
    ['com fonte desconhecida', { unreadable: [{ source: 'x' }] }],
    ['com fonte que não é objeto', { unreadable: [3] }],
    ['com ação que não é objeto', { actions: [null] }],
    ['com ação desconhecida', { actions: [{ kind: 'delete' }] }],
    ['com tarefa sem id', { actions: [{ kind: 'openTask' }] }],
    [
      'com ajuste sem o bloco',
      { actions: [{ kind: 'proposeAdjustment', processId: 'p-1' }] },
    ],
    ['com execução filha sem id', { actions: [{ kind: 'explainRun' }] }],
  ])('recusa a explicação %s', (_case, fields) => {
    expect(toPathExplanation({ ...EMPTY, ...fields })).toBeNull();
  });
});

describe('toPathExplanation: o que vem incompleto', () => {
  it('lê as três ações do contrato', () => {
    const actions = [
      { kind: 'openTask', taskId: 't-1' },
      { kind: 'proposeAdjustment', processId: 'p-1', stepId: 'sub/alcada' },
      { kind: 'explainRun', runId: 'run-2' },
    ];

    expect(toPathExplanation({ ...EMPTY, actions })?.actions).toEqual(actions);
  });

  it('descarta os candidatos quando um deles não tem id', () => {
    const waiting = { candidates: [{ kind: 'person' }] };

    expect(firstStatement({ waiting })?.waiting?.candidates).toEqual([]);
  });

  it('não lê como resposta o "pode responder" que não é sim nem não', () => {
    const waiting = { eligible: 'sim' };

    expect(firstStatement({ waiting })?.waiting?.eligible).toBeUndefined();
  });

  it('descarta a regra com modo desconhecido ou saída sem id', () => {
    expect(firstStatement({ rule: { mode: 'x' } })?.rule).toBeUndefined();
    expect(
      firstStatement({ rule: { mode: 'manual', exits: [{}] } })?.rule,
    ).toBeUndefined();
  });

  it('usa o id como nome da saída sem nome', () => {
    const rule = { mode: 'manual', exits: [{ id: 'ok' }] };

    expect(firstStatement({ rule })?.rule?.exits).toEqual([
      { id: 'ok', name: 'ok', condition: null, isDefault: false },
    ]);
  });

  it('ignora a versão que não é um inteiro positivo', () => {
    const read = toPathExplanation({ ...EMPTY, processVersion: 0 });

    expect(read?.processVersion).toBeUndefined();
  });

  it('mantém a limitação quando a referência dela não é reconhecida', () => {
    const limitations = [{ code: 'x', text: 'Texto.', reference: {} }];

    const read = toPathExplanation({ ...EMPTY, limitations });

    expect(read?.limitations[0]?.reference).toBeUndefined();
  });

  it.each([
    ['guarda a fonte que não respondeu', 'execution', 'execution'],
    ['ignora a fonte que não conhece', 'other', undefined],
  ])('%s', (_name, source, expected) => {
    const limitations = [
      { code: 'source_unavailable', text: 'Texto.', source },
    ];

    const read = toPathExplanation({ ...EMPTY, limitations });

    expect(read?.limitations).toHaveLength(1);
    expect(read?.limitations[0]?.source).toBe(expected);
  });
});
