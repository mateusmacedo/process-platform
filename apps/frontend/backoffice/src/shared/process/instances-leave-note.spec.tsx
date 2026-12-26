import { render, screen } from '@testing-library/react';

import { InstancesLeaveNote } from './instances-leave-note';
import type { StepInstance } from './step-instance';

const INSTANCE: StepInstance = { mode: 'parallel', number: 2, total: 3 };
const INTERRUPTS = { interrupting: true };
const KEEPS_GOING = { interrupting: false };

describe('InstancesLeaveNote', () => {
  it('diz que a exceção que interrompe encerra todas as instâncias', () => {
    render(
      <InstancesLeaveNote
        instance={INSTANCE}
        exceptions={[KEEPS_GOING, INTERRUPTS]}
      />,
    );

    expect(screen.getByText(/encerra todas as instâncias/)).toBeTruthy();
  });

  it.each([
    ['a etapa não se repete', undefined, [INTERRUPTS]],
    ['nenhuma exceção interrompe', INSTANCE, [KEEPS_GOING]],
    ['não há exceção', INSTANCE, []],
  ])('não aparece quando %s', (_case, instance, exceptions) => {
    const { container } = render(
      <InstancesLeaveNote instance={instance} exceptions={exceptions} />,
    );

    expect(container.firstChild).toBeNull();
  });
});
