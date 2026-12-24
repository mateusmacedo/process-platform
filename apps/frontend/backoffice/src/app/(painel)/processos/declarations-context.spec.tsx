import { render, screen } from '@testing-library/react';

import { DeclarationsProvider, useDeclarations } from './declarations-context';
import type { Declarations } from './model/declarations';
import { SAMPLE_DECLARATIONS } from './model/declarations-test-kit';

function ErrorCount() {
  return <p>{`${useDeclarations().errors.length} erros`}</p>;
}

function renderWith(value: Declarations | undefined) {
  render(
    <DeclarationsProvider value={value}>
      <ErrorCount />
    </DeclarationsProvider>,
  );
}

describe('DeclarationsProvider', () => {
  it('entrega as definições do documento', () => {
    renderWith(SAMPLE_DECLARATIONS);

    expect(screen.getByText('2 erros')).toBeDefined();
  });

  it('entrega definições vazias ao documento que não declara nada', () => {
    renderWith(undefined);

    expect(screen.getByText('0 erros')).toBeDefined();
  });
});
