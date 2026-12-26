import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockData } from '../model/blocks';
import type { EventTriggerType } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { toProcessGraph } from '../process-graph';
import { InterruptingField } from './interrupting-field';

const REJOINS: ProcessIssue = {
  key: 'boundary-path-rejoins:borda',
  severity: 'warning',
  nodeId: 'borda',
  message: 'O caminho da borda volta ao fluxo da atividade.',
};

interface OpenParams {
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
}

function open({ data, issues = [] }: OpenParams = {}) {
  const update = vi.fn();
  const [node] = toProcessGraph({
    nodes: [
      {
        id: 'borda',
        type: 'exception',
        position: { x: 0, y: 0 },
        data: { label: 'Borda', ...data },
      },
    ],
    edges: [],
  }).nodes;
  render(<InterruptingField node={node} issues={issues} update={update} />);
  return update;
}

const captures = (type: EventTriggerType) => ({
  eventDefinitions: [{ id: 'd', type }],
});

const checkbox = () =>
  screen.getByRole<HTMLInputElement>('checkbox', {
    name: 'Interrompe a atividade (sem marcar, abre um caminho a mais)',
  });

describe('InterruptingField', () => {
  it('interrompe a atividade até a pessoa desmarcar', () => {
    const update = open();

    expect(checkbox().checked).toBe(true);
    fireEvent.click(checkbox());

    expect(update).toHaveBeenCalledWith({ interrupting: false });
  });

  it('trava na borda de erro, que sempre interrompe, e diz por quê', () => {
    open({ data: captures('error') });

    expect(checkbox().disabled).toBe(true);
    expect(
      screen.getByText('A captura de um erro sempre interrompe a atividade.')
        .id,
    ).toBe(checkbox().getAttribute('aria-describedby'));
  });

  it('deixa voltar a interromper a borda de erro que um desenho trouxe sem interromper', () => {
    const update = open({
      data: { ...captures('error'), interrupting: false },
    });

    fireEvent.click(checkbox());

    expect(update).toHaveBeenCalledWith({ interrupting: true });
  });

  it.each(['escalation', 'signal', 'message', 'timer'] as const)(
    'deixa a borda de %s sem interromper',
    (type) => {
      const update = open({ data: captures(type) });

      fireEvent.click(checkbox());

      expect(update).toHaveBeenCalledWith({ interrupting: false });
    },
  );

  it('mostra ali o aviso do caminho que volta ao fluxo da atividade', () => {
    open({
      data: { ...captures('timer'), interrupting: false },
      issues: [REJOINS],
    });

    expect(screen.getByText(REJOINS.message).id).toBe(
      checkbox().getAttribute('aria-describedby'),
    );
  });
});
