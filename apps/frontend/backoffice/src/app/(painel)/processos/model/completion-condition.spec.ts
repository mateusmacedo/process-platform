import { completionExamples, keyToPin } from './completion-condition';
import { block } from './test-graph';

const TWO_APPROVE =
  'size(etapas.diretoria.saida.filter(s, s == "Aprovado")) >= 2';

describe('condição de conclusão', () => {
  it('dá à aprovação os exemplos da primeira resposta e de dois aprovarem', () => {
    expect(
      completionExamples({ kind: 'approval', stepKey: 'diretoria' }),
    ).toEqual([
      {
        label: 'basta a primeira resposta',
        expression: 'repeticao.concluidas >= 1.0',
      },
      { label: 'dois aprovam', expression: TWO_APPROVE },
    ]);
  });

  it('dá à tarefa de pessoa, que não tem parecer favorável, só o da primeira resposta', () => {
    const examples = completionExamples({
      kind: 'human-task',
      stepKey: 'cotar',
    });

    expect(examples.map(({ label }) => label)).toEqual([
      'basta a primeira resposta',
    ]);
  });

  it('pede a gravação da chave sugerida só quando a condição a cita e ela não foi escrita', () => {
    const suggested = block({ id: 'a', type: 'approval' });
    const written = block({
      id: 'a',
      type: 'approval',
      data: { key: 'diretoria' },
    });
    const cited = { stepKey: 'diretoria', condition: TWO_APPROVE };

    expect(keyToPin({ node: suggested, ...cited })).toBe('diretoria');
    expect(keyToPin({ node: written, ...cited })).toBeUndefined();
    expect(
      keyToPin({ node: suggested, stepKey: 'diretoria', condition: 'true' }),
    ).toBeUndefined();
  });
});
