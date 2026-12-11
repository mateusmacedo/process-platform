import { versionSteps } from './version-steps';

describe('versionSteps', () => {
  it('lê o nome, o tipo e os campos de cada etapa, inclusive as de dentro do subprocesso', () => {
    const steps = versionSteps({
      version: 2,
      graph: {
        nodes: [
          {
            id: 'order',
            type: 'human-task',
            data: {
              label: 'Pedido',
              fields: [
                {
                  id: 'f-valor',
                  label: 'Valor',
                  type: 'number',
                  required: true,
                },
              ],
            },
          },
          {
            id: 'payment',
            type: 'subprocess',
            data: {
              label: 'Pagamento',
              process: {
                nodes: [
                  {
                    id: 'check',
                    type: 'approval',
                    data: { label: 'Conferir' },
                  },
                ],
              },
            },
          },
        ],
      },
    });

    expect(steps.get('order')).toEqual({
      label: 'Pedido',
      kind: 'human-task',
      fields: [
        { id: 'f-valor', label: 'Valor', type: 'number', required: true },
      ],
    });
    expect(steps.get('payment/check')).toEqual({
      label: 'Conferir',
      kind: 'approval',
      fields: [],
    });
  });

  it('ignora o nó fora do formato e o desenho sem nós', () => {
    expect(
      versionSteps({ graph: { nodes: ['x', { type: 'task' }] } }).size,
    ).toBe(0);
    expect(versionSteps({}).size).toBe(0);
  });
});
