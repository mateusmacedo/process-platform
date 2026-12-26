import type { InstanceItem, StepInstance } from './step-instance';
import { byInstanceNumber, stepInstanceText } from './step-instance-text';

function instance(item?: InstanceItem): StepInstance {
  return { mode: 'parallel', number: 2, total: 3, item };
}

describe('stepInstanceText', () => {
  it('diz qual instância é, de quantas', () => {
    expect(stepInstanceText(instance())).toBe('Instância 2 de 3');
  });

  it('acrescenta o item da lista', () => {
    expect(stepInstanceText(instance('Fornecedor B'))).toBe(
      'Instância 2 de 3: Fornecedor B',
    );
    expect(stepInstanceText(instance(2.5))).toBe('Instância 2 de 3: 2.5');
  });

  it('escreve a linha do grupo em "chave: valor", com a caixa como "Sim" ou "Não"', () => {
    const row = { nome: 'Gráfica Sul', urgente: true, retira: false };

    expect(stepInstanceText(instance(row))).toBe(
      'Instância 2 de 3, nome: Gráfica Sul, urgente: Sim, retira: Não',
    );
  });
});

describe('byInstanceNumber', () => {
  it('põe as instâncias na ordem dos números, sem mudar a lista recebida', () => {
    const received: readonly StepInstance[] = [
      { mode: 'parallel', number: 3, total: 3 },
      { mode: 'parallel', number: 1, total: 3 },
    ];

    expect(byInstanceNumber(received).map(({ number }) => number)).toEqual([
      1, 3,
    ]);
    expect(received[0]?.number).toBe(3);
  });
});
