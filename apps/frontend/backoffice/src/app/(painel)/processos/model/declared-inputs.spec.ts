import { declaredInputs } from './declared-inputs';
import { block } from './test-graph';

describe('declaredInputs', () => {
  it('lista as entradas com chave válida, sem espaços em volta', () => {
    const subprocess = block({
      id: 'sub',
      type: 'subprocess',
      data: {
        dataInputs: [
          { id: 'i1', key: ' minimo ', expression: 'etapas.pedido.total' },
          { id: 'i2', key: 'Chave Ruim', expression: '1' },
        ],
      },
    });

    expect([...declaredInputs(subprocess)]).toEqual(['minimo']);
  });

  it('sem entradas, devolve o conjunto vazio', () => {
    expect(declaredInputs(block({ id: 'sub', type: 'subprocess' })).size).toBe(
      0,
    );
  });
});
