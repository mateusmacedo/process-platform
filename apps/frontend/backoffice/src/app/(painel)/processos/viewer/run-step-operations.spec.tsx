import { render, screen } from '@testing-library/react';

import { RunStepOperations } from './run-step-operations';

const OPERATION = {
  key: ':Operation_reservar',
  label: '"Reservar produto", de "Estoque"',
  chosen: true,
};

describe('RunStepOperations', () => {
  it('mostra a linha do transporte da operação importada', () => {
    render(
      <RunStepOperations
        operations={[{ ...OPERATION, transport: 'POST /produtos' }]}
      />,
    );

    expect(screen.getByText('Transporte: POST /produtos')).toBeDefined();
  });

  it('não mostra linha na operação sem contrato', () => {
    render(<RunStepOperations operations={[OPERATION]} />);

    expect(screen.queryByText(/Transporte/)).toBeNull();
  });
});
