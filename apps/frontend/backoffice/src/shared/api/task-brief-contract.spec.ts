import { toTaskBrief } from './task-brief-contract';
import { PURCHASE_DATA } from './task-brief-test-kit';

const STEP_NAME = 'Aprovar compra';

describe('toTaskBrief', () => {
  it('lê o assunto, as instruções, o resultado esperado e os dados do processo', () => {
    const value = {
      subject: 'Compra de Notebook',
      instructions: 'Confira o orçamento antes de decidir.',
      expectedResult: 'Compra aprovada ou recusada.',
      processData: PURCHASE_DATA,
    };

    expect(toTaskBrief({ value, stepName: STEP_NAME })).toEqual(value);
  });

  it('usa o nome da etapa na tarefa sem assunto e deixa de fora o que veio nulo', () => {
    const value = { instructions: null, expectedResult: null };

    expect(toTaskBrief({ value, stepName: STEP_NAME })).toEqual({
      subject: STEP_NAME,
    });
  });
});
