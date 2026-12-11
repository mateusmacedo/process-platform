import { fieldKeys, stepFieldName } from './field-keys';
import type { StepField } from './fields';

const AMOUNT: StepField = {
  id: 'f-valor',
  label: 'Valor do pedido',
  type: 'number',
  required: true,
};

describe('stepFieldName', () => {
  it('usa o nome dado ou, sem nome, a posição do campo', () => {
    expect(stepFieldName({ field: AMOUNT, position: 1 })).toBe(
      'Valor do pedido',
    );
    expect(
      stepFieldName({ field: { ...AMOUNT, label: '  ' }, position: 3 }),
    ).toBe('Campo 3');
  });
});

describe('fieldKeys', () => {
  it('sugere a chave pelo nome do campo ou pela posição dele, e numera a repetida', () => {
    const fields: readonly StepField[] = [
      AMOUNT,
      { id: 'f2', label: 'Valor do pedido', type: 'text', required: false },
      { id: 'f3', label: '  ', type: 'text', required: false },
      {
        id: 'f4',
        label: 'Prazo',
        type: 'date',
        required: false,
        key: 'entrega',
      },
    ];

    expect([...fieldKeys(fields)]).toEqual([
      ['f-valor', 'valor_do_pedido'],
      ['f2', 'valor_do_pedido_2'],
      ['f3', 'campo_3'],
      ['f4', 'entrega'],
    ]);
  });

  it('desvia das chaves que o motor preenche em toda etapa', () => {
    const fields: readonly StepField[] = [
      { id: 'f1', label: 'Parecer', type: 'long-text', required: false },
      { id: 'f2', label: 'Outro', type: 'text', required: false, key: 'saida' },
    ];

    expect([...fieldKeys(fields).values()]).toEqual(['parecer_2', 'saida_2']);
  });
});
