import { render, screen } from '@testing-library/react';

import { OffPageConnector } from './off-page-connector';

const DESCRIPTION = 'conexão de Revisar para Aprovar';

describe('OffPageConnector', () => {
  it('diz de onde a ligação sai, a letra do par e a folha em que continua', () => {
    render(
      <OffPageConnector
        letter="A"
        direction="out"
        otherSheet={2}
        description={DESCRIPTION}
      />,
    );

    expect(
      screen.getByText(`A: ${DESCRIPTION}, continua na folha 2`),
    ).toBeTruthy();
    expect(screen.getByText('folha 2')).toBeTruthy();
  });

  it('diz de que folha a ligação vem, com a seta vazada no lugar da cheia', () => {
    const { container, unmount } = render(
      <OffPageConnector
        letter="A"
        direction="out"
        otherSheet={2}
        description={DESCRIPTION}
      />,
    );
    const thrown = container.querySelector('svg')?.outerHTML;
    unmount();

    const { container: other } = render(
      <OffPageConnector
        letter="A"
        direction="in"
        otherSheet={1}
        description={DESCRIPTION}
        stacked
      />,
    );

    expect(screen.getByText(`A: ${DESCRIPTION}, vem da folha 1`)).toBeTruthy();
    expect(other.querySelector('svg')?.outerHTML).not.toBe(thrown);
  });
});
