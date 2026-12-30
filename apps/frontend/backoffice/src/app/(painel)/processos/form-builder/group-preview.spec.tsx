import { render, screen } from '@testing-library/react';

import { NOT_CHECKED_HERE } from '@/shared/process/field-check';

import { FormPreview } from './form-preview';

describe('FormPreview com grupo', () => {
  it('mostra os subcampos com o controle da tarefa e avisa que não confere', () => {
    render(
      <FormPreview
        kind="human-task"
        fields={[
          {
            id: 'g',
            label: 'Sócios',
            type: 'group',
            required: false,
            fields: [
              {
                id: 's1',
                label: 'CNPJ',
                type: 'text',
                required: false,
                check: {
                  connectionId: 'conn-1',
                  path: '/cnpj/{valor}',
                  message: 'CNPJ não encontrado.',
                  whenUnavailable: 'block',
                },
              },
              { id: 's2', label: 'Notas', type: 'long-text', required: false },
              {
                id: 's3',
                label: 'Contrato',
                type: 'file',
                required: false,
                file: { types: ['pdf'], maxBytes: 1000 },
              },
            ],
          },
        ]}
      />,
    );

    expect(
      screen.getByRole('textbox', { name: 'Sócios, linha 1, Notas' }).tagName,
    ).toBe('TEXTAREA');
    expect(screen.getByLabelText('Sócios, linha 1, Contrato')).toBeDefined();
    expect(screen.getByText(NOT_CHECKED_HERE)).toBeDefined();
  });
});
