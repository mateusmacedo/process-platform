import {
  panelPathOrHome,
  signInPageUrl,
  signInRouteUrl,
} from './session-routes';

describe('panelPathOrHome', () => {
  it('mantém um caminho do painel, com a query', () => {
    expect(panelPathOrHome('/processos/tarefas?x=1')).toBe(
      '/processos/tarefas?x=1',
    );
  });

  it.each([
    null,
    undefined,
    '',
    'quadro',
    'https://evil.example',
    '//evil.example',
    '/\\evil.example',
  ])('troca %s pela entrada do painel', (path) => {
    expect(panelPathOrHome(path)).toBe('/');
  });
});

describe('signInRouteUrl', () => {
  it('leva o caminho de volta para o BFF', () => {
    expect(signInRouteUrl('/quadro?card=1')).toBe(
      '/auth/login?returnTo=%2Fquadro%3Fcard%3D1',
    );
  });

  it('sem caminho de volta, não manda o parâmetro', () => {
    expect(signInRouteUrl(null)).toBe('/auth/login');
    expect(signInRouteUrl('/')).toBe('/auth/login');
  });

  it('descarta destino de outro site', () => {
    expect(signInRouteUrl('//evil.example')).toBe('/auth/login');
  });
});

describe('signInPageUrl', () => {
  it('leva o caminho de volta para a página de entrar', () => {
    expect(signInPageUrl('/quadro')).toBe('/entrar?returnTo=%2Fquadro');
  });

  it('sem caminho de volta, é só a página de entrar', () => {
    expect(signInPageUrl(undefined)).toBe('/entrar');
  });
});
