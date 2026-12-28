import { render } from '@testing-library/react';

import { BrandLogo, BrandSignet } from './brand';

describe('BrandLogo', () => {
  it('mostra o nome do painel como texto, e nunca como marcação', () => {
    const { container } = render(<BrandLogo name="<b>Vendas & Cia</b>" />);

    expect(container.querySelector('text')?.textContent).toBe(
      '<b>Vendas & Cia</b>',
    );
    expect(container.querySelector('b')).toBeNull();
  });

  it('é decorativo: o nome do link vem do rótulo dele', () => {
    const { container } = render(<BrandLogo name="Painel" />);

    expect(container.querySelector('svg')?.getAttribute('aria-hidden')).toBe(
      'true',
    );
  });
});

describe('BrandSignet', () => {
  it('traz só o símbolo, sem texto', () => {
    const { container } = render(<BrandSignet />);

    expect(container.querySelector('svg.sidebar-brand-narrow')).toBeTruthy();
    expect(container.querySelector('text')).toBeNull();
  });
});
