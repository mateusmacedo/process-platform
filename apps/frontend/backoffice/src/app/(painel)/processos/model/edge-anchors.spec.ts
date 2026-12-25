import {
  type EdgeAnchors,
  normalizedAnchor,
  readAnchors,
  withAnchor,
} from './edge-anchors';

const RIGHT_MIDDLE = { side: 'right', at: 0.5 } as const;
const LEFT_QUARTER = { side: 'left', at: 0.25 } as const;

describe('normalizedAnchor', () => {
  it('guarda a posição em centésimos', () => {
    expect(normalizedAnchor({ side: 'top', at: 0.33333 })).toEqual({
      side: 'top',
      at: 0.33,
    });
  });

  it.each([
    ['antes do começo', -0.2, 0],
    ['no começo', 0, 0],
    ['no fim', 1, 1],
    ['depois do fim', 1.4, 1],
  ])('mantém dentro do lado a posição %s', (_place, at, expected) => {
    expect(normalizedAnchor({ side: 'left', at }).at).toBe(expected);
  });
});

describe('withAnchor', () => {
  it('prende uma ponta sem mexer na outra, sempre na mesma ordem', () => {
    const anchors = withAnchor({
      anchors: { target: LEFT_QUARTER },
      end: 'source',
      anchor: RIGHT_MIDDLE,
    });

    expect(JSON.stringify(anchors)).toBe(
      JSON.stringify({ source: RIGHT_MIDDLE, target: LEFT_QUARTER }),
    );
  });

  it('solta uma ponta e mantém a outra', () => {
    expect(
      withAnchor({
        anchors: { source: RIGHT_MIDDLE, target: LEFT_QUARTER },
        end: 'target',
        anchor: undefined,
      }),
    ).toStrictEqual({ source: RIGHT_MIDDLE });
  });

  it('não guarda nada quando nenhuma ponta fica presa', () => {
    expect(
      withAnchor({
        anchors: { source: RIGHT_MIDDLE },
        end: 'source',
        anchor: undefined,
      }),
    ).toBeUndefined();
    expect(
      withAnchor({ anchors: undefined, end: 'target', anchor: undefined }),
    ).toBeUndefined();
  });
});

describe('readAnchors', () => {
  it('lê as duas pontas, e só o lado e a posição de cada uma', () => {
    const anchors: EdgeAnchors = {
      source: RIGHT_MIDDLE,
      target: LEFT_QUARTER,
    };

    const reading = readAnchors({
      source: { ...RIGHT_MIDDLE, color: 'azul' },
      target: LEFT_QUARTER,
      other: true,
    });

    expect(reading).toStrictEqual({ anchors, adjusted: 0 });
  });

  it.each([
    ['no começo do lado', 0],
    ['no fim do lado', 1],
  ])('aceita a ponta %s', (_place, at) => {
    expect(readAnchors({ source: { side: 'top', at } })).toStrictEqual({
      anchors: { source: { side: 'top', at } },
      adjusted: 0,
    });
  });

  it.each([
    ['ausentes', undefined],
    ['vazias', {}],
  ])('não ajusta nada com as âncoras %s', (_state, value) => {
    expect(readAnchors(value)).toStrictEqual({
      anchors: undefined,
      adjusted: 0,
    });
  });

  it.each([
    ['com lado desconhecido', { side: 'middle', at: 0.5 }],
    ['sem lado', { at: 0.5 }],
    ['sem posição', { side: 'top' }],
    ['com posição em texto', { side: 'top', at: '0.5' }],
    ['antes do começo do lado', { side: 'top', at: -0.1 }],
    ['depois do fim do lado', { side: 'top', at: 1.1 }],
    ['nula', null],
  ])('tira a ponta %s, conta o ajuste e mantém a outra', (_state, source) => {
    expect(readAnchors({ source, target: LEFT_QUARTER })).toStrictEqual({
      anchors: { target: LEFT_QUARTER },
      adjusted: 1,
    });
  });

  it('tira de uma vez as âncoras que não são um objeto', () => {
    expect(readAnchors('esquerda')).toStrictEqual({
      anchors: undefined,
      adjusted: 1,
    });
  });
});
