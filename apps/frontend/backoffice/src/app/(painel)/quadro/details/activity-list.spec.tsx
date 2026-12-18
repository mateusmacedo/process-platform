import { render, screen } from '@testing-library/react';
import { ActivityList } from './activity-list';
import type { ActivityLineView } from './use-card-readings';

const LINE: ActivityLineView = {
  id: 'evento-1',
  at: '2026-12-17T12:00:00Z',
  text: 'Movido de A fazer para Em andamento.',
};

describe('ActivityList', () => {
  it('diz quem fez o efeito, quando uma pessoa fez', () => {
    render(<ActivityList lines={[{ ...LINE, actor: 'Ana' }]} />);

    expect(screen.getByText('por Ana,')).toBeTruthy();
  });

  it('diz que foi uma automação, com o nome dela', () => {
    render(
      <ActivityList
        lines={[
          {
            ...LINE,
            actor: 'Regra do quadro',
            automation: 'Pai acompanha os filhos',
          },
        ]}
      />,
    );

    expect(
      screen.getByText('feito pela automação Pai acompanha os filhos,'),
    ).toBeTruthy();
    expect(screen.queryByText(/Regra do quadro/)).toBeNull();
  });

  it('não diz quem fez quando a linha não traz ator nem automação', () => {
    render(<ActivityList lines={[LINE]} />);

    expect(screen.queryByText(/^por /)).toBeNull();
    expect(screen.queryByText(/^feito pela automação/)).toBeNull();
  });
});
