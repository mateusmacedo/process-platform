import { notationOf } from './block-notation';
import type { BlockData } from './blocks';
import { nodeNotation } from './node-notation';
import { block } from './test-graph';

interface NotationForParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function notationFor({ type, data = {} }: NotationForParams) {
  return nodeNotation(block({ id: 'node', type, data }));
}

describe('nodeNotation', () => {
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
