import { render, screen } from '@testing-library/react';

import { NOT_CHECKED_HERE } from '@/shared/process/field-check';

import { FieldInput } from './simulation-field-input';

describe('FieldInput da simulação', () => {
  it('diz que o campo conferido por API não é conferido ali', () => {
    render(
      <FieldInput
        field={{
          id: 'f-1',
          label: 'CNPJ',
          type: 'text',
          required: false,
          check: {
            connectionId: 'conn-1',
            path: '/cnpj/{valor}',
            message: 'CNPJ não encontrado.',
            whenUnavailable: 'allow',
          },
        }}
        id="s-1"
        value={undefined}
        onChange={vi.fn()}
      />,
    );

    expect(screen.getByText(NOT_CHECKED_HERE)).toBeTruthy();
  });
});
