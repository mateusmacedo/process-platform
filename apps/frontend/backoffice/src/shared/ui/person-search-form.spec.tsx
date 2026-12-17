import { fireEvent, render, screen } from '@testing-library/react';

import { PersonSearchForm } from './person-search-form';

function renderForm(
  control: Partial<Parameters<typeof PersonSearchForm>[0]['control']> = {},
) {
  const search = vi.fn();
  render(
    <PersonSearchForm
      control={{ busy: false, failure: null, search, ...control }}
    />,
  );
  return search;
}

function typeQuery(text: string) {
  fireEvent.change(screen.getByLabelText('Buscar pessoa por nome ou e-mail'), {
    target: { value: text },
  });
}

describe('PersonSearchForm', () => {
  it('busca o texto digitado, sem os espaços das pontas', () => {
    const search = renderForm();

    typeQuery('  ana  ');
    fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));

    expect(search).toHaveBeenCalledWith('ana');
  });

  it('busca também ao enviar o formulário com Enter', () => {
    const search = renderForm();

    typeQuery('bia');
    fireEvent.submit(screen.getByRole('button', { name: 'Buscar' }));

    expect(search).toHaveBeenCalledWith('bia');
  });

  it('não busca texto em branco e deixa o botão desabilitado', () => {
    const search = renderForm();

    typeQuery('   ');
    fireEvent.submit(screen.getByRole('button', { name: 'Buscar' }));

    expect(search).not.toHaveBeenCalled();
    expect(
      screen.getByRole('button', { name: 'Buscar' }).hasAttribute('disabled'),
    ).toBe(true);
  });

  it('não busca de novo enquanto uma busca está em andamento', () => {
    const search = renderForm({ busy: true });

    typeQuery('ana');
    fireEvent.submit(screen.getByRole('button', { name: 'Buscar' }));

    expect(search).not.toHaveBeenCalled();
    expect(
      screen.getByRole('button', { name: 'Buscar' }).hasAttribute('disabled'),
    ).toBe(true);
  });

  it('mostra a falha da busca', () => {
    renderForm({ failure: 'Não foi possível buscar agora.' });

    expect(screen.getByRole('alert').textContent).toBe(
      'Não foi possível buscar agora.',
    );
  });

  it('não mostra aviso quando não há falha', () => {
    renderForm();

    expect(screen.queryByRole('alert')).toBeNull();
  });
});
