import { render, screen, within } from '@testing-library/react';

import { RunStepActivities } from './run-step-activities';

describe('RunStepActivities', () => {
  it('não mostra nada sem atividade em execução', () => {
    const { container } = render(<RunStepActivities waits={[]} />);

    expect(container.firstChild).toBeNull();
  });

  it('diz a atividade que a etapa executa, sem botão', () => {
    render(
      <RunStepActivities
        waits={[{ activationId: 'token-5', title: 'Enviar e-mail' }]}
      />,
    );

    const section = screen.getByRole('region', { name: 'Atividade' });

    expect(within(section).getByText('Executando: Enviar e-mail')).toBeTruthy();
    expect(within(section).queryByRole('button')).toBeNull();
  });

  it('lista uma linha por atividade em execução', () => {
    render(
      <RunStepActivities
        waits={[
          { activationId: 'token-5', title: 'Enviar e-mail' },
          { activationId: 'token-6', title: 'Requisição HTTP' },
        ]}
      />,
    );

    expect(
      screen.getAllByRole('listitem').map((item) => item.textContent),
    ).toEqual(['Executando: Enviar e-mail', 'Executando: Requisição HTTP']);
  });
});
