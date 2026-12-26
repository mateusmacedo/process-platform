import { screen } from '@testing-library/react';

import type { BlockKind } from '../model/blocks';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const SHARED_DATA =
  /lê este texto antes de decidir e vê também o que as etapas anteriores recolheram\./;

function renderStep(type: BlockKind) {
  renderBlock({
    graph: { nodes: [block({ id: 'step', type })], edges: [] },
    nodeId: 'step',
  });
}

describe('BlockProperties: ajuda do que a pessoa lê na tarefa', () => {
  it.each(['human-task', 'approval'] as const)(
    'avisa, nas instruções da etapa %s, que quem recebe a tarefa vê os dados das etapas anteriores',
    (type) => {
      renderStep(type);

      expect(screen.getByLabelText('Instruções')).toBeTruthy();
      expect(screen.getByText(SHARED_DATA)).toBeTruthy();
    },
  );

  it('diz que quem recebe a tarefa lê o resultado esperado', () => {
    renderStep('human-task');

    expect(screen.getByLabelText('Resultado esperado')).toBeTruthy();
    expect(
      screen.getByText('Quem recebe a tarefa lê este texto antes de decidir.'),
    ).toBeTruthy();
  });
});
