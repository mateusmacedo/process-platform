import { loadPage } from './navigation';

describe('loadPage', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('carrega a página inteira no endereço', () => {
    const assign = vi.fn();
    vi.stubGlobal('location', { assign });

    loadPage('/quadro');

    expect(assign).toHaveBeenCalledWith('/quadro');
  });
});
