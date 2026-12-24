/** A notação, os textos e os detalhes dos eventos de erro com definição de evento. */
import { nodeDetail } from '../nodes/node-details';
import { nodeNotation } from './block-notation';
import { SAMPLE_DECLARATIONS } from './declarations-test-kit';
import { exceptionTriggerText } from './exceptions';
import { block } from './test-graph';

const ERRORS = {
  eventDefinitions: [
    { id: 'd-1', type: 'error' as const, errorRef: 'e-pedido' },
    { id: 'd-2', type: 'error' as const, errorRef: 'e-estoque' },
  ],
};
const ONE = { eventDefinitions: [ERRORS.eventDefinitions[0]] };

describe('notação dos eventos de erro', () => {
  it('desenha o erro, ou o múltiplo com mais de uma definição', () => {
    const end = (data: typeof ONE) =>
      nodeNotation(block({ id: 'f', type: 'end', data }));
    const boundary = (data: typeof ONE) =>
      nodeNotation(block({ id: 'b', type: 'exception', data }));

    expect(end(ONE)).toMatchObject({ marker: 'error' });
    expect(end(ERRORS)).toMatchObject({ marker: 'multiple-throw' });
    expect(boundary(ERRORS)).toMatchObject({ marker: 'multiple' });
  });

  it('diz os erros capturados na legenda da borda', () => {
    const text = exceptionTriggerText({
      data: { ...ERRORS, label: 'b' },
      declarations: SAMPLE_DECLARATIONS,
    });

    expect(text).toBe('Erro: Pedido inválido, Sem estoque');
  });

  it('diz os erros que o Fim lança, com o desfecho quando há', () => {
    const lone = nodeDetail({
      ...block({ id: 'f', type: 'end', data: ONE }),
      declarations: SAMPLE_DECLARATIONS,
    });
    const withOutcome = nodeDetail({
      ...block({
        id: 'f',
        type: 'end',
        data: { ...ERRORS, outcome: 'completed' },
      }),
      declarations: SAMPLE_DECLARATIONS,
    });

    expect(lone).toBe('Lança: Pedido inválido');
    expect(withOutcome).toContain(' · Lança: Pedido inválido, Sem estoque');
  });
});
