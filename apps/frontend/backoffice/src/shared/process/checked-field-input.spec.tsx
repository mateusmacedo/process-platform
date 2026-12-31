import { render, screen } from '@testing-library/react';

import type { TaskField } from '@/shared/api/task-contract';
import { CheckedFieldInput } from './checked-field-input';

const PLAIN: TaskField = {
  id: 'cnpj',
  label: 'CNPJ',
  type: 'text',
  required: false,
};

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'block',
} as const;

function renderStatus(field: TaskField): HTMLElement {
  render(
    <CheckedFieldInput
      field={field}
      value=""
      state={undefined}
      focusSignal={0}
      onChange={vi.fn()}
      onLeave={vi.fn()}
      onRetry={vi.fn()}
    />,
  );
  return screen.getByRole('status');
}

describe('CheckedFieldInput', () => {
  it('reserva a linha do andamento antes da conferência começar', () => {
    const status = renderStatus({ ...PLAIN, check: CHECK });

    expect(status.textContent).toBe('');
    expect(status.style.minHeight).toBe('1.5em');
  });

  it('não reserva espaço no campo sem conferência', () => {
    expect(renderStatus(PLAIN).style.minHeight).toBe('');
  });
});
