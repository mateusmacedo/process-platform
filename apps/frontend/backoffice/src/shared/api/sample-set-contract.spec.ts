import {
  toSampleSet,
  toSampleSetData,
  toSampleSets,
} from './sample-set-contract';

const SUMMARY = {
  sampleSetId: 's-1',
  name: 'Caso feliz',
  author: 'p-ana',
  updatedAt: '2026-12-30T12:00:00Z',
  expiresAt: '2027-03-30T12:00:00Z',
  revision: 2,
};

describe('toSampleSet', () => {
  it('lê só os campos do contrato', () => {
    expect(toSampleSet({ ...SUMMARY, extra: true })).toEqual(SUMMARY);
  });

  it.each([
    ['o que não é objeto', 'conjunto'],
    ['sem identificador', { ...SUMMARY, sampleSetId: '' }],
    ['sem nome', { ...SUMMARY, name: undefined }],
    ['sem autor', { ...SUMMARY, author: 7 }],
    ['com data de alteração inválida', { ...SUMMARY, updatedAt: 'ontem' }],
    ['sem prazo', { ...SUMMARY, expiresAt: undefined }],
    ['com revisão que não é contagem', { ...SUMMARY, revision: -1 }],
  ])('recusa a resposta %s', (_case, value) => {
    expect(toSampleSet(value)).toBeNull();
  });
});

describe('toSampleSetData', () => {
  const answers = [{ nodeId: 'n-1' }];

  it('devolve o início, a entrada e as respostas como foram guardados', () => {
    const start = { kind: 'manual' };
    const input = { total: 10 };

    expect(toSampleSetData({ ...SUMMARY, start, input, answers })).toEqual({
      ...SUMMARY,
      start,
      input,
      answers,
    });
  });

  it('deixa de fora o início e a entrada que não são objetos', () => {
    const read = toSampleSetData({
      ...SUMMARY,
      start: 'manual',
      input: null,
      answers,
    });

    expect(read).toStrictEqual({ ...SUMMARY, answers });
  });

  it('recusa o conjunto sem lista de respostas ou sem um campo do resumo', () => {
    expect(toSampleSetData({ ...SUMMARY, answers: {} })).toBeNull();
    expect(toSampleSetData({ ...SUMMARY, name: '', answers })).toBeNull();
  });
});

describe('toSampleSets', () => {
  it('lê a lista e recusa a lista com um item malformado', () => {
    expect(toSampleSets({ items: [SUMMARY] })).toEqual([SUMMARY]);
    expect(toSampleSets({ items: [SUMMARY, {}] })).toBeNull();
    expect(toSampleSets([SUMMARY])).toBeNull();
  });
});
