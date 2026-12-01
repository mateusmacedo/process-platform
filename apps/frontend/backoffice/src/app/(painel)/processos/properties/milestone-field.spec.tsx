import { fireEvent, render, screen } from '@testing-library/react';

import { compiled } from '../model/plan-compile-test-kit';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { MilestoneField } from './milestone-field';

function nodeWith(data: ProcessNode['data']): ProcessNode {
  const [node] = toProcessGraph({
    nodes: [{ ...block({ id: 'review', type: 'human-task' }), data }],
    edges: [],
  }).nodes;
  return node as ProcessNode;
}

function renderField(node: ProcessNode) {
  const update = vi.fn();
  render(
    <MilestoneField
      field="milestone"
      node={node}
      graph={{ nodes: [node], edges: [] }}
      lanes={[]}
      update={update}
    />,
  );
  return update;
}

describe('MilestoneField', () => {
  it('mostra o marco do bloco e grava o nome novo', () => {
    const update = renderField(
      nodeWith({ label: 'Revisar', milestone: 'Em revisão' }),
    );
    const input = screen.getByLabelText('Marco do quadro') as HTMLInputElement;
    const helpId = input.getAttribute('aria-describedby') ?? '';

    expect(input.value).toBe('Em revisão');
    expect(document.getElementById(helpId)?.textContent).toContain(
      'o quadro vinculado leva o card',
    );
    fireEvent.change(input, { target: { value: 'Pronto para revisão' } });

    expect(update).toHaveBeenCalledWith({ milestone: 'Pronto para revisão' });
  });

  it('tira o marco quando o campo fica vazio', () => {
    const update = renderField(
      nodeWith({ label: 'Revisar', milestone: 'Em revisão' }),
    );

    fireEvent.change(screen.getByLabelText('Marco do quadro'), {
      target: { value: '' },
    });

    expect(update).toHaveBeenCalledWith({ milestone: undefined });
  });
});

describe('marco do bloco no roteiro', () => {
  it('leva o nome sem os espaços das pontas e deixa de fora o nome em branco', () => {
    const named = block({
      id: 'review',
      type: 'human-task',
      data: { label: 'Revisar', milestone: '  Em revisão ' },
    });
    const blank = block({
      id: 'review',
      type: 'human-task',
      data: { label: 'Revisar', milestone: '   ' },
    });

    expect(compiled(named)?.milestone).toBe('Em revisão');
    expect(compiled(blank)?.milestone).toBeUndefined();
  });
});
