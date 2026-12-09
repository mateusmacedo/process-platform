import { render, screen } from '@testing-library/react';

import {
  ServiceProviders,
  serviceServer,
  workspaceSession,
} from '../processos/service-test-kit';
import BoardPage, { metadata } from './page';

describe('BoardPage', () => {
  it('mostra o título e, sem espaço de trabalho ativo, pede para escolher um', () => {
    render(
      <ServiceProviders
        api={serviceServer({}).api}
        session={workspaceSession(null)}
      >
        <BoardPage />
      </ServiceProviders>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Quadro' }),
    ).toBeTruthy();
    expect(screen.getByText('Beta')).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe(
      'Escolha um espaço de trabalho para ver os quadros.',
    );
    expect(screen.queryByRole('region')).toBeNull();
  });

  it('define o título da aba', () => {
    expect(metadata.title).toBe('Quadro');
  });
});
