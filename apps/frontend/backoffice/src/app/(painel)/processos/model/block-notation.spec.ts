import { nodeNotation, notationCaption, notationOf } from './block-notation';
import { BLOCK_SPECS } from './block-specs';
import type { BlockData } from './blocks';
import { block } from './test-graph';

interface NotationForParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function notationFor({ type, data = {} }: NotationForParams) {
  return nodeNotation(block({ id: 'node', type, data }));
}

describe('notationOf', () => {
  it('dá a cada um dos vinte e um tipos um nome em BPMN e termos de busca', () => {
    expect(BLOCK_SPECS).toHaveLength(21);
    for (const spec of BLOCK_SPECS) {
      const { bpmnName, keywords, interrupting } = notationOf(spec.kind);

      expect(bpmnName).not.toBe('');
      expect(keywords.length).toBeGreaterThan(0);
      expect(keywords).toEqual(keywords.map((word) => word.toLowerCase()));
      expect(interrupting).toBe(true);
    }
  });

  it.each([
    ['start', 'start-event', 'none', 'Evento de início'],
    [
      'wait-event',
      'intermediate-event',
      'message',
      'Evento intermediário de captura',
    ],
    ['timer', 'intermediate-event', 'timer', 'Evento intermediário de timer'],
    ['exception', 'boundary-event', 'error', 'Evento de borda de erro'],
    ['end', 'end-event', 'none', 'Evento de fim'],
    ['task', 'task', 'none', 'Tarefa'],
    ['human-task', 'task', 'user', 'Tarefa de usuário'],
    ['approval', 'task', 'approval', 'Tarefa de usuário'],
    ['automated-task', 'task', 'service', 'Tarefa de serviço'],
    ['send-message', 'task', 'send', 'Tarefa de envio'],
    ['for-each', 'task', 'multi-instance', 'Atividade multi-instância'],
    ['subprocess', 'subprocess', 'collapsed', 'Subprocesso'],
    ['decision', 'gateway', 'exclusive', 'Gateway exclusivo (divergente)'],
    ['merge', 'gateway', 'exclusive', 'Gateway exclusivo (convergente)'],
    [
      'inclusive-split',
      'gateway',
      'inclusive',
      'Gateway inclusivo (divergente)',
    ],
    [
      'inclusive-join',
      'gateway',
      'inclusive',
      'Gateway inclusivo (convergente)',
    ],
    ['parallel-split', 'gateway', 'parallel', 'Gateway paralelo (divergente)'],
    ['parallel-join', 'gateway', 'parallel', 'Gateway paralelo (convergente)'],
    ['loop', 'gateway', 'loop', 'Atividade em laço'],
    ['annotation', 'annotation', 'none', 'Anotação de texto'],
  ] as const)(
    'desenha %s como %s com o marcador %s: %s',
    (kind, shape, marker, bpmnName) => {
      expect(notationOf(kind)).toMatchObject({ shape, marker, bpmnName });
    },
  );

  it('marca como adaptação só a Aprovação e o Laço', () => {
    const adapted = BLOCK_SPECS.filter((spec) => notationOf(spec.kind).adapted);

    expect(adapted.map((spec) => spec.kind)).toEqual(['approval', 'loop']);
  });
});

describe('nodeNotation', () => {
  it('desenha o Início manual sem marcador', () => {
    expect(notationFor({ type: 'start' })).toEqual(notationOf('start'));
    expect(notationFor({ type: 'start', data: { trigger: 'manual' } })).toEqual(
      notationOf('start'),
    );
  });

  it('marca o Início pelo gatilho de mensagem ou de agendamento', () => {
    expect(
      notationFor({ type: 'start', data: { trigger: 'message' } }),
    ).toMatchObject({
      shape: 'start-event',
      marker: 'message',
      bpmnName: 'Evento de início por mensagem',
    });
    expect(
      notationFor({ type: 'start', data: { trigger: 'schedule' } }),
    ).toMatchObject({
      shape: 'start-event',
      marker: 'timer',
      bpmnName: 'Evento de início por timer',
    });
  });

  it('marca a exceção por erro ou por tempo esgotado', () => {
    expect(notationFor({ type: 'exception' })).toEqual(notationOf('exception'));
    expect(
      notationFor({ type: 'exception', data: { exceptionTrigger: 'error' } }),
    ).toMatchObject({ marker: 'error', interrupting: true });
    expect(
      notationFor({ type: 'exception', data: { exceptionTrigger: 'timeout' } }),
    ).toMatchObject({
      shape: 'boundary-event',
      marker: 'timer',
      bpmnName: 'Evento de borda de timer',
      interrupting: true,
    });
  });

  it.each(['error', 'timeout'] as const)(
    'marca a exceção por %s que não interrompe a atividade',
    (exceptionTrigger) => {
      const notation = notationFor({
        type: 'exception',
        data: {
          exceptionTrigger,
          interrupting: false,
        },
      });

      expect(notation.interrupting).toBe(false);
    },
  );

  it('trata como adaptação só a exceção por erro que não interrompe, que o BPMN não tem', () => {
    const open = { interrupting: false } as const;

    expect(
      notationFor({
        type: 'exception',
        data: { exceptionTrigger: 'error', ...open },
      }).adapted,
    ).toBe(true);
    expect(
      notationFor({
        type: 'exception',
        data: { exceptionTrigger: 'timeout', ...open },
      }).adapted,
    ).toBe(false);
    expect(
      notationFor({ type: 'exception', data: { exceptionTrigger: 'error' } })
        .adapted,
    ).toBe(false);
  });

  it('só deixa de interromper no evento de borda', () => {
    const task = notationFor({ type: 'task', data: { interrupting: false } });

    expect(task.interrupting).toBe(true);
  });

  it('desenha o subprocesso que chama outro processo como atividade de chamada', () => {
    const called = { definitionId: 'p-1', name: 'Compras', version: 2 };

    expect(notationFor({ type: 'subprocess' })).toEqual(
      notationOf('subprocess'),
    );
    expect(notationFor({ type: 'subprocess', data: { called } })).toMatchObject(
      {
        shape: 'call-activity',
        marker: 'collapsed',
        bpmnName: 'Atividade de chamada',
      },
    );
  });

  it('usa a notação do tipo nos demais blocos', () => {
    expect(notationFor({ type: 'decision' })).toEqual(notationOf('decision'));
  });

  it('conta o nó de tipo desconhecido como Etapa', () => {
    expect(notationFor({ type: 'unknown' })).toEqual(notationOf('task'));
  });
});

describe('notationCaption', () => {
  it('diz o nome em BPMN do tipo que tem par exato', () => {
    expect(notationCaption(notationOf('decision'))).toBe(
      'BPMN: Gateway exclusivo (divergente)',
    );
  });

  it('avisa que o tipo adaptado é próprio da plataforma', () => {
    expect(notationCaption(notationOf('approval'))).toBe(
      'Próprio da plataforma; no BPMN, o mais próximo é Tarefa de usuário',
    );
  });
});

describe('nodeNotation: escalação e sinal', () => {
  const contained = (...types: readonly ('escalation' | 'signal')[]) =>
    types.map((type, index) => ({ id: `d-${index}`, type }));

  it.each([
    ['end', ['escalation'], 'escalation-throw', 'Evento de fim de escalação'],
    ['end', ['signal'], 'signal-throw', 'Evento de fim de sinal'],
    ['end', ['signal', 'signal'], 'multiple-throw', 'Evento de fim múltiplo'],
    [
      'throw-event',
      ['escalation'],
      'escalation-throw',
      'Evento intermediário de lançamento de escalação',
    ],
    [
      'throw-event',
      ['signal', 'escalation'],
      'multiple-throw',
      'Evento intermediário de lançamento múltiplo',
    ],
    ['throw-event', [], 'none', 'Evento intermediário de lançamento'],
    ['exception', ['escalation'], 'escalation', 'Evento de borda de escalação'],
    ['exception', ['signal'], 'signal', 'Evento de borda de sinal'],
    [
      'wait-event',
      ['signal'],
      'signal',
      'Evento intermediário de captura de sinal',
    ],
    [
      'wait-event',
      ['signal', 'signal'],
      'multiple',
      'Evento intermediário de captura múltiplo',
    ],
  ] as const)('%s com %j', (type, types, marker, bpmnName) => {
    const notation = nodeNotation({
      type,
      data: { label: 'Evento', eventDefinitions: contained(...types) },
    });

    expect(notation).toMatchObject({ marker, bpmnName });
  });

  it('aceita a borda de sinal sem interromper, sem marcar adaptação', () => {
    const notation = nodeNotation({
      type: 'exception',
      data: {
        label: 'Pago',
        interrupting: false,
        eventDefinitions: contained('signal'),
      },
    });

    expect(notation.interrupting).toBe(false);
    expect(notation.adapted).toBeFalsy();
  });
});
