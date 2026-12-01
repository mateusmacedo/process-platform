import { compiled } from './plan-compile-test-kit';
import { block } from './test-graph';

describe('compilePlan: dados entre etapas', () => {
  it('leva a chave escrita no bloco e a decisão automática com as condições dos ramos', () => {
    const decision = block({
      id: 'd',
      type: 'decision',
      data: {
        label: 'Valor alto?',
        key: 'faixa',
        automatic: true,
        branches: [
          {
            id: 'alto',
            label: 'Alto',
            condition: ' etapas.pedido.valor > 1000 ',
          },
          { id: 'baixo', label: 'Baixo' },
        ],
        defaultBranchId: 'baixo',
      },
    });

    const step = compiled(decision);

    expect(step).toMatchObject({
      key: 'faixa',
      automatic: true,
      defaultExitId: 'baixo',
    });
    expect(step?.exits[0]?.condition).toBe('etapas.pedido.valor > 1000');
  });

  it('deixa a decisão manual sem a marca de automática e o bloco de passagem sem chave', () => {
    const manual = block({ id: 'd', type: 'decision', data: { branches: [] } });
    const timer = block({ id: 't', type: 'timer', data: { key: 'espera' } });

    expect(compiled(manual)?.automatic).toBeUndefined();
    expect(compiled(timer)?.key).toBeUndefined();
  });

  it('leva a chave escrita e o valor inicial de cada campo, e sugere a chave que falta', () => {
    const data = {
      fields: [
        {
          id: 'a',
          label: 'Total',
          type: 'number',
          required: false,
          key: 'soma',
          initial: ' etapas.pedido.valor * 2 ',
        },
        { id: 'b', label: 'Parecer', type: 'text', required: false },
      ],
    } as const;

    const step = compiled(block({ id: 'x', type: 'task', data }));

    expect(step?.fields).toEqual([
      {
        id: 'a',
        label: 'Total',
        type: 'number',
        required: false,
        key: 'soma',
        initial: 'etapas.pedido.valor * 2',
      },
      {
        id: 'b',
        label: 'Parecer',
        type: 'text',
        required: false,
        key: 'parecer_2',
      },
    ]);
  });

  it('leva os campos do resultado da Tarefa automatizada e do envio de mensagem', () => {
    const resultFields = [
      { id: 'r', label: 'Protocolo', type: 'text', required: true },
    ] as const;

    const automated = compiled(
      block({
        id: 'a',
        type: 'automated-task',
        data: { fields: resultFields },
      }),
    );
    const message = compiled(
      block({ id: 'm', type: 'send-message', data: { fields: resultFields } }),
    );

    expect(automated?.fields).toEqual([
      { ...resultFields[0], key: 'protocolo' },
    ]);
    expect(message?.fields).toEqual([{ ...resultFields[0], key: 'protocolo' }]);
  });

  it('leva as entradas e as saídas do subprocesso, só as de chave válida, sem repetição e com expressão', () => {
    const data = {
      dataInputs: [
        {
          id: 'i1',
          key: ' minimo ',
          expression: ' etapas.pedido.valor / 100 ',
        },
        { id: 'i2', key: 'minimo', expression: 'etapas.pedido.outro' },
        { id: 'i3', key: 'Sem chave', expression: 'true' },
        { id: 'i4', key: 'vazia', expression: '  ' },
      ],
      dataOutputs: [{ id: 'o1', key: '', expression: 'true' }],
    };

    const step = compiled(block({ id: 's', type: 'subprocess', data }));

    expect(step?.dataInputs).toEqual([
      { key: 'minimo', expression: 'etapas.pedido.valor / 100' },
    ]);
    expect(step?.dataOutputs).toBeUndefined();
  });
});
