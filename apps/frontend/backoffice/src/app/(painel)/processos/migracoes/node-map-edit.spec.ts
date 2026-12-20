import { failed } from '@/shared/api/api-result';
import {
  idsWithoutSameId,
  initialNodeMap,
  nodeMapToSave,
  refusalText,
} from './node-map-edit';

const ORIGIN = [
  { id: 'a', name: 'Receber' },
  { id: 'b', name: 'Aprovar' },
];
const TARGET = [
  { id: 'a', name: 'Receber pedido' },
  { id: 'c', name: 'Pagar' },
];

describe('initialNodeMap', () => {
  it('mapeia pelo mesmo ID quando o destino tem o nó e mantém o que o plano já diz', () => {
    expect(initialNodeMap({ b: 'c' }, ORIGIN, TARGET)).toEqual({
      a: 'a',
      b: 'c',
    });
  });

  it('deixa sem correspondência o nó que não tem mesmo ID no destino', () => {
    expect(initialNodeMap({}, ORIGIN, TARGET)).toEqual({ a: 'a', b: '' });
  });
});

describe('nodeMapToSave', () => {
  it('leva só os nós com destino escolhido', () => {
    expect(nodeMapToSave({ a: 'a', b: '' })).toEqual({ a: 'a' });
  });
});

describe('idsWithoutSameId', () => {
  it('aponta os nós de origem cujo ID não existe no destino', () => {
    expect([...idsWithoutSameId(ORIGIN, TARGET)]).toEqual(['b']);
  });
});

describe('refusalText', () => {
  it('mostra o detalhe do problema na recusa 422', () => {
    const result = failed({
      kind: 'invalid',
      status: 422,
      problem: {
        type: 'x',
        title: 'Mapa inválido',
        status: 422,
        detail: 'O nó c não existe no destino.',
      },
    });
    expect(refusalText(result.error)).toBe('O nó c não existe no destino.');
  });

  it('usa a mensagem de tela quando a recusa não é 422', () => {
    const result = failed({ kind: 'server', status: 500 });
    expect(refusalText(result.error)).toBe(result.error.message);
  });
});
