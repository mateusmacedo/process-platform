import { render, screen } from '@testing-library/react';

import {
  PlanOfDocumentProvider,
  usePlanOfDocument,
} from './plan-of-document-context';
import type { PlanOfDocument } from './run-view-http';

function Probe() {
  const planOf = usePlanOfDocument();
  return <p>{planOf({}) === null ? 'sem roteiro' : 'com roteiro'}</p>;
}

describe('usePlanOfDocument', () => {
  it('entrega a função que o provider recebeu', () => {
    const planOf: PlanOfDocument = () => null;

    render(
      <PlanOfDocumentProvider value={planOf}>
        <Probe />
      </PlanOfDocumentProvider>,
    );

    expect(screen.getByText('sem roteiro')).toBeTruthy();
  });

  it('falha, dizendo o que falta, fora do provider', () => {
    const quiet = vi.spyOn(console, 'error').mockImplementation(() => {});

    expect(() => render(<Probe />)).toThrow(
      'usePlanOfDocument fora do PlanOfDocumentProvider.',
    );

    quiet.mockRestore();
  });
});
