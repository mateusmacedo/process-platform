import { notationCaption, notationOf } from './block-notation';
import { BLOCK_SPECS } from './block-specs';

describe('notationOf', () => {
  it('dá a cada um dos vinte e cinco tipos um nome em BPMN e termos de busca', () => {
    expect(BLOCK_SPECS).toHaveLength(25);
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
    ['script-task', 'task', 'script', 'Tarefa de script'],
    ['send-message', 'task', 'send', 'Tarefa de envio'],
    ['receive-task', 'task', 'receive', 'Tarefa de recebimento'],
    ['for-each', 'task', 'multi-instance', 'Atividade multi-instância'],
    ['subprocess', 'subprocess', 'collapsed', 'Subprocesso'],
    ['decision', 'gateway', 'exclusive', 'Gateway exclusivo (divergente)'],
    ['event-gateway', 'gateway', 'event-based', 'Gateway baseado em eventos'],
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
    ['data-object', 'data-object', 'none', 'Objeto de dados'],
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
