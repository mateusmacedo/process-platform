import { searchBlockSpecs } from './block-search';
import { BLOCK_SPECS, specOf } from './block-specs';
import type { BlockSpec } from './blocks';

interface KindsForParams {
  readonly query: string;
  readonly specs?: readonly BlockSpec[];
}

function kindsFor({ query, specs = BLOCK_SPECS }: KindsForParams) {
  return searchBlockSpecs({ specs, query }).map((spec) => spec.kind);
}

describe('searchBlockSpecs', () => {
  it('devolve todos, na ordem recebida, com a consulta vazia', () => {
    const reversed = [...BLOCK_SPECS].reverse();

    expect(searchBlockSpecs({ specs: reversed, query: '' })).toEqual(reversed);
    expect(searchBlockSpecs({ specs: reversed, query: '   ' })).toEqual(
      reversed,
    );
  });

  it('acha pelo nome em BPMN os sete desvios de gateway, e não a Etapa', () => {
    expect(kindsFor({ query: 'gateway' })).toEqual([
      'decision',
      'event-gateway',
      'merge',
      'inclusive-split',
      'inclusive-join',
      'parallel-split',
      'parallel-join',
    ]);
  });

  it('acha pelo nome sem diferenciar maiúscula nem acento', () => {
    expect(kindsFor({ query: 'DECISAO' })).toEqual(
      expect.arrayContaining(['decision', 'inclusive-split']),
    );
  });

  it('acha pela dica', () => {
    expect(kindsFor({ query: 'condição for atendida' })).toEqual([
      'inclusive-split',
    ]);
  });

  it.each([
    ['xor', ['decision', 'merge']],
    ['user task', ['human-task', 'approval']],
    ['call activity', ['subprocess']],
  ])('acha "%s" pelos termos de quem conhece BPMN', (query, expected) => {
    expect(kindsFor({ query })).toEqual(expected);
  });

  it.each([
    ['início por mensagem', ['start']],
    ['início por timer', ['start']],
    ['borda de timer', ['exception']],
    ['atividade de chamada', ['subprocess']],
  ])('acha "%s", nome de uma variação do tipo', (query, expected) => {
    expect(kindsFor({ query })).toEqual(expected);
  });

  it('casa a palavra da consulta só com o começo de uma palavra', () => {
    expect(kindsFor({ query: 'or gateway' })).toEqual([
      'inclusive-split',
      'inclusive-join',
    ]);
    expect(kindsFor({ query: 'ateway' })).toEqual([]);
  });

  it('começa uma palavra depois de um sinal, como o hífen de "e-mail"', () => {
    expect(kindsFor({ query: 'mail' })).toEqual(['send-message']);
  });

  it('exige todas as palavras da consulta, em qualquer ordem', () => {
    expect(kindsFor({ query: 'paralelo gateway' })).toEqual([
      'parallel-split',
      'parallel-join',
    ]);
    expect(kindsFor({ query: 'paralelo decisão' })).toEqual([]);
  });

  it('devolve a lista vazia quando nada casa', () => {
    expect(kindsFor({ query: 'inexistente' })).toEqual([]);
  });

  it('não acrescenta tipo que não veio na lista', () => {
    const specs = [specOf('task'), specOf('end')];

    expect(kindsFor({ query: '', specs })).toEqual(['task', 'end']);
    expect(kindsFor({ query: 'gateway', specs })).toEqual([]);
  });
});
