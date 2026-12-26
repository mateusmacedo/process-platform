import { readInputs } from './read-inputs';
import { block } from './test-graph';

describe('entradas que o desenho lê', () => {
  it('acha cada entrada uma vez, em qualquer campo do bloco', () => {
    const nodes = [
      block({
        id: 'a',
        type: 'human-task',
        data: { label: 'Conferir', subject: '"Pedido " + entrada.numero' },
      }),
      block({
        id: 'b',
        type: 'decision',
        data: {
          label: 'Valor alto?',
          branches: [
            {
              id: 'yes',
              label: 'Sim',
              condition: 'entrada.valor > 10 && entrada.numero != ""',
            },
          ],
        },
      }),
    ];

    expect(readInputs({ nodes })).toEqual(['numero', 'valor']);
  });

  it('ignora o título, o bloco chamado entrada, o nome incompleto e o desenho de dentro', () => {
    const nodes = [
      block({
        id: 'a',
        type: 'task',
        data: {
          label: 'Ler entrada.titulo',
          subject: 'etapas.entrada.valor + minhaentrada.valor + entrada.',
        },
      }),
      block({
        id: 'b',
        type: 'subprocess',
        data: {
          label: 'Dentro',
          process: {
            nodes: [
              block({
                id: 'c',
                type: 'task',
                data: { label: 'C', subject: 'entrada.de_dentro' },
              }),
            ],
            edges: [],
          },
        },
      }),
    ];

    expect(readInputs({ nodes })).toEqual([]);
  });
});
