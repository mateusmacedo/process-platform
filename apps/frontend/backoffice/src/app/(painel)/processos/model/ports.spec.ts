import {
  APPROVED_HANDLE,
  EXPIRED_HANDLE,
  findOutputPort,
  inputLimit,
  inputPortLabel,
  type OutputPort,
  outputHandles,
  outputPortLabel,
  outputPorts,
  REJECTED_HANDLE,
  TRANSITION_TEXT,
} from './ports';
import { block, decisionBranches } from './test-graph';

describe('outputHandles', () => {
  it('dá a saída única, um ponto por ramo ou nenhum', () => {
    expect(outputHandles(block({ id: 't', type: 'task' }))).toEqual(['out']);
    expect(
      outputHandles(
        block({
          id: 'd',
          type: 'decision',
          data: { branches: decisionBranches },
        }),
      ),
    ).toEqual(['yes', 'no']);
    expect(outputHandles(block({ id: 'd', type: 'decision' }))).toEqual([]);
    expect(outputHandles(block({ id: 'e', type: 'end' }))).toEqual([]);
  });

  it('abre a saída de prazo expirado só quando a espera tem prazo', () => {
    expect(outputHandles(block({ id: 'w', type: 'wait-event' }))).toEqual([
      'received',
    ]);
    expect(
      outputHandles(
        block({
          id: 'w',
          type: 'wait-event',
          data: { deadline: { amount: 48, unit: 'hours' } },
        }),
      ),
    ).toEqual(['received', 'expired']);
  });

  it('abre a saída de prazo expirado da Tarefa humana só com o prazo de atendimento, depois da saída normal', () => {
    const task = block({ id: 't', type: 'human-task' });
    const timed = block({
      id: 't',
      type: 'human-task',
      data: { dueIn: { amount: 2, unit: 'days' } },
    });

    expect(outputHandles(task)).toEqual(['out']);
    expect(outputHandles(timed)).toEqual(['out', 'expired']);
  });

  it('abre a saída de prazo expirado da Aprovação com o prazo, depois dos pareceres', () => {
    const approval = block({
      id: 'a',
      type: 'approval',
      data: { dueIn: { amount: 1, unit: 'days' } },
    });

    expect(outputHandles(approval)).toEqual([
      APPROVED_HANDLE,
      REJECTED_HANDLE,
      EXPIRED_HANDLE,
    ]);
  });

  it('tira a saída de prazo expirado quando a política do vencimento é abrir intervenção ou reatribuir', () => {
    const due = { amount: 2, unit: 'days' } as const;
    const withPolicy = (type: 'human-task' | 'approval', onExpiry: string) =>
      outputHandles(
        block({
          id: 't',
          type,
          data: { dueIn: due, onExpiry: onExpiry as 'reassign' },
        }),
      );

    expect(withPolicy('human-task', 'open-incident')).toEqual(['out']);
    expect(withPolicy('human-task', 'reassign')).toEqual(['out']);
    expect(withPolicy('approval', 'open-incident')).toEqual([
      APPROVED_HANDLE,
      REJECTED_HANDLE,
    ]);
    expect(withPolicy('human-task', 'expired-path')).toEqual([
      'out',
      'expired',
    ]);
  });

  it('mantém a saída de prazo expirado da espera por evento, que não tem política de vencimento', () => {
    const wait = block({
      id: 'w',
      type: 'wait-event',
      data: {
        deadline: { amount: 1, unit: 'days' },
        onExpiry: 'open-incident',
      },
    });

    expect(outputHandles(wait)).toEqual(['received', 'expired']);
  });

  it('não abre a saída de prazo expirado nos tipos sem prazo de atendimento', () => {
    const task = block({
      id: 't',
      type: 'task',
      data: { dueIn: { amount: 1, unit: 'days' } },
    });

    expect(outputHandles(task)).toEqual(['out']);
  });

  it('dá à Aprovação as duas saídas fixas, com a favorável primeiro', () => {
    const approval = block({ id: 'a', type: 'approval' });

    expect(outputHandles(approval)).toEqual([APPROVED_HANDLE, REJECTED_HANDLE]);
    expect(inputLimit(approval)).toBe('one');
  });

  it('dá ao Laço a entrada múltipla e as saídas Repetir e Limite atingido, com a de repetir primeiro', () => {
    const loop = block({ id: 'l', type: 'loop', data: { label: 'Revisar' } });

    expect(inputLimit(loop)).toBe('many');
    expect(outputPorts(loop)).toEqual([
      { id: 'next', meaning: 'repeat', label: 'Repetir' },
      { id: 'exhausted', meaning: 'exhausted', label: 'Limite atingido' },
    ]);
    expect(
      outputPortLabel({ node: loop, port: outputPorts(loop)[1] as OutputPort }),
    ).toBe('Saída Limite atingido de Revisar');
    expect(TRANSITION_TEXT.repeat).toBe('Repetição');
  });
});

describe('outputPorts', () => {
  it('dá o significado de cada saída', () => {
    const split = block({
      id: 'p',
      type: 'parallel-split',
      data: { branches: decisionBranches },
    });
    const exception = block({
      id: 'x',
      type: 'exception',
      data: { eventDefinitions: [{ id: 'd', type: 'timer' }] },
    });

    expect(outputPorts(split).map((port) => port.meaning)).toEqual([
      'parallel',
      'parallel',
    ]);
    expect(outputPorts(exception)).toEqual([
      { id: 'out', meaning: 'exception', label: 'Tempo esgotado' },
    ]);
  });

  it('acha a saída pelo id', () => {
    const wait = block({ id: 'w', type: 'wait-event' });

    expect(findOutputPort({ node: wait, handle: 'received' })?.label).toBe(
      'Evento recebido',
    );
    expect(findOutputPort({ node: wait, handle: 'expired' })).toBeUndefined();
  });

  it('nomeia os pareceres da Aprovação e o significado de cada um', () => {
    const approval = block({ id: 'a', type: 'approval' });

    expect(outputPorts(approval)).toEqual([
      { id: 'approved', meaning: 'approved', label: 'Aprovado' },
      { id: 'rejected', meaning: 'rejected', label: 'Rejeitado' },
    ]);
    expect(TRANSITION_TEXT.approved).toBe('Aprovação');
    expect(TRANSITION_TEXT.rejected).toBe('Rejeição');
  });
});

describe('saída de prazo expirado da Tarefa humana e da Aprovação', () => {
  it('dá à saída o nome e o significado da expiração', () => {
    const task = block({
      id: 't',
      type: 'human-task',
      data: { label: 'Preencher o pedido', dueIn: { amount: 2, unit: 'days' } },
    });
    const expired = findOutputPort({ node: task, handle: EXPIRED_HANDLE });
    if (!expired) {
      throw new Error('porta ausente');
    }

    expect(expired).toEqual({
      id: 'expired',
      meaning: 'expired',
      label: 'Prazo expirado',
    });
    expect(outputPortLabel({ node: task, port: expired })).toBe(
      'Saída Prazo expirado de Preencher o pedido',
    );
    expect(TRANSITION_TEXT.expired).toBe('Expiração');
  });

  it('mantém sem nome a saída normal da Tarefa humana com prazo', () => {
    const task = block({
      id: 't',
      type: 'human-task',
      data: { label: 'Preencher', dueIn: { amount: 2, unit: 'days' } },
    });
    const [next] = outputPorts(task);
    if (!next) {
      throw new Error('porta ausente');
    }

    expect(next).toEqual({ id: 'out', meaning: 'next' });
    expect(outputPortLabel({ node: task, port: next })).toBe(
      'Saída de Preencher',
    );
  });
});

describe('nomes acessíveis das portas', () => {
  it('nomeia entrada, saída única, ramo e desfecho', () => {
    const task = block({ id: 't', type: 'task', data: { label: 'Analisar' } });
    const decision = block({
      id: 'd',
      type: 'decision',
      data: { label: 'Aprovado?', branches: decisionBranches },
    });
    const wait = block({
      id: 'w',
      type: 'wait-event',
      data: { label: 'Resposta' },
    });
    const [yes] = outputPorts(decision);
    const [received] = outputPorts(wait);
    const [next] = outputPorts(task);
    if (!yes || !received || !next) {
      throw new Error('portas ausentes');
    }

    expect(inputPortLabel(task)).toBe('Entrada de Analisar');
    expect(outputPortLabel({ node: task, port: next })).toBe(
      'Saída de Analisar',
    );
    expect(outputPortLabel({ node: decision, port: yes })).toBe(
      'Ramo Sim de Aprovado?',
    );
    expect(outputPortLabel({ node: wait, port: received })).toBe(
      'Saída Evento recebido de Resposta',
    );
  });

  it('nomeia a saída da Aprovação pelo parecer', () => {
    const approval = block({
      id: 'a',
      type: 'approval',
      data: { label: 'Aprovar compra' },
    });
    const rejected = findOutputPort({ node: approval, handle: 'rejected' });
    if (!rejected) {
      throw new Error('porta ausente');
    }

    expect(outputPortLabel({ node: approval, port: rejected })).toBe(
      'Saída Rejeitado de Aprovar compra',
    );
  });
});

describe('saída da borda de escalação e de sinal', () => {
  const labelOf = (data: Record<string, unknown>) =>
    outputPorts(block({ id: 'b', type: 'exception', data }))[0].label;

  it.each([
    ['Escalação', { eventDefinitions: [{ id: 'd', type: 'escalation' }] }],
    ['Sinal', { eventDefinitions: [{ id: 'd', type: 'signal' }] }],
    ['Mensagem', { eventDefinitions: [{ id: 'd', type: 'message' }] }],
    [
      'Evento capturado',
      {
        eventDefinitions: [
          { id: 'd', type: 'signal' },
          { id: 'e', type: 'escalation' },
        ],
      },
    ],
    ['Evento capturado', { eventDefinitionRefs: ['r-1'] }],
  ])('rotula como %s', (label, data) => {
    expect(labelOf({ label: 'Borda', ...data })).toBe(label);
  });
});
