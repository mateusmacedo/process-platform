import { fireEvent, render, screen } from '@testing-library/react';

import { SupportCode } from './support-code';

function stubClipboard(writeText: (text: string) => Promise<void>): void {
  vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
}

describe('SupportCode', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('mostra o código e o copia', async () => {
    const writeText = vi.fn(async () => undefined);
    stubClipboard(writeText);
    render(<SupportCode code="req-1" />);

    fireEvent.click(screen.getByRole('button', { name: 'Copiar código' }));

    expect(
      await screen.findByRole('button', { name: 'Código copiado' }),
    ).toBeDefined();
    expect(writeText).toHaveBeenCalledWith('req-1');
    expect(screen.getByText('req-1')).toBeDefined();
  });

  it('diz quando o navegador não deixa copiar', async () => {
    stubClipboard(async () => {
      throw new Error('negado');
    });
    render(<SupportCode code="req-1" />);

    fireEvent.click(screen.getByRole('button', { name: 'Copiar código' }));

    expect(
      await screen.findByRole('button', {
        name: 'O navegador não deixou copiar',
      }),
    ).toBeDefined();
  });
});
