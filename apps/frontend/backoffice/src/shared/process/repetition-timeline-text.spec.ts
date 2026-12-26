import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { timelineText } from './timeline-text';

interface Fact {
  readonly type: string;
  readonly body: Readonly<Record<string, unknown>>;
}

function textOf({ type, body }: Fact): string {
  return timelineText(
    fakeTimelineEntry({ type, body: { stepName: 'Cotar', ...body } }),
  );
}

describe('timelineText: etapa que se repete', () => {
  it('diz quantas instâncias a etapa abre e como', () => {
    const type = 'run.repetition-started.v1';

    expect(
      textOf({ type, body: { mode: 'parallel', instancesToGenerate: 3 } }),
    ).toBe('Etapa "Cotar": abre 3 instâncias ao mesmo tempo');
    expect(
      textOf({ type, body: { mode: 'sequential', instancesToGenerate: 0 } }),
    ).toBe('Etapa "Cotar": nenhuma instância para abrir, e o processo segue');
  });

  it('diz o que encerrou a etapa e quantas instâncias foram dispensadas', () => {
    const body = {
      mode: 'parallel',
      created: 3,
      completed: 2,
      terminated: 1,
      ending: 'completion_condition',
    };

    expect(textOf({ type: 'run.repetition-ended.v1', body })).toBe(
      'Etapa "Cotar": a condição de conclusão encerrou a etapa: 2 concluídas e 1 dispensada',
    );
  });

  it('diz que a condição de conclusão não se calculou, com o motivo', () => {
    const body = {
      expression: 'repeticao.concluidas >= 1',
      message: 'tipos diferentes',
    };

    expect(textOf({ type: 'run.repetition-problem.v1', body })).toBe(
      'Etapa "Cotar": a condição de conclusão não se calculou e valeu como falsa: tipos diferentes',
    );
  });

  it('fica com a frase curta quando o fato não traz as contagens', () => {
    expect(textOf({ type: 'run.repetition-started.v1', body: {} })).toBe(
      'Etapa "Cotar": começou a se repetir',
    );
    expect(textOf({ type: 'run.repetition-ended.v1', body: {} })).toBe(
      'Etapa "Cotar": terminou de se repetir',
    );
    expect(textOf({ type: 'run.repetition-problem.v1', body: {} })).toBe(
      'Etapa "Cotar": a condição de conclusão não se calculou e valeu como falsa',
    );
  });

  it('usa o endereço da etapa quando ela não tem nome', () => {
    const body = { stepName: '', step: 'cotar' };

    expect(textOf({ type: 'run.repetition-started.v1', body })).toBe(
      'Etapa "cotar": começou a se repetir',
    );
  });

  it('diz que a condição de conclusão dispensou a tarefa e retirou a intervenção', () => {
    const body = { reason: 'completion_condition' };

    expect(textOf({ type: 'task.withdrawn.v1', body })).toBe(
      'Tarefa dispensada: a condição de conclusão encerrou a etapa',
    );
    expect(textOf({ type: 'run.incident-withdrawn.v1', body })).toBe(
      'Intervenção retirada: a condição de conclusão encerrou a etapa',
    );
  });
});
