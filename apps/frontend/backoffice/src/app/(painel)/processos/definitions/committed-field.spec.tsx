import { fireEvent, render, screen } from '@testing-library/react';

import { CommittedField } from './committed-field';

function renderField(refusal?: string, help?: string) {
  const onCommit = vi.fn(() => refusal);
  render(
    <CommittedField label="Nome" value="a" help={help} onCommit={onCommit} />,
  );
  return { onCommit, field: screen.getByRole('textbox', { name: 'Nome' }) };
}

describe('CommittedField', () => {
  it('não grava o texto que não mudou nem com outra tecla', () => {
    const { onCommit, field } = renderField();

    fireEvent.blur(field);
    fireEvent.change(field, { target: { value: 'b' } });
    fireEvent.keyDown(field, { key: 'Tab' });

    expect(onCommit).not.toHaveBeenCalled();
  });

  it('grava no Enter e mostra a recusa no lugar da ajuda', () => {
    const { onCommit, field } = renderField('Nome repetido.', 'Ajuda');

    expect(screen.getByText('Ajuda').className).toBe('form-text');
    fireEvent.change(field, { target: { value: 'b' } });
    fireEvent.keyDown(field, { key: 'Enter' });

    expect(onCommit).toHaveBeenCalledWith('b');
    expect(screen.getByText('Nome repetido.').className).toContain(
      'invalid-feedback',
    );
    expect(field.getAttribute('aria-invalid')).toBe('true');
  });
});
