import { panelPathOrHome, signInPageUrl } from './session-routes';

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

describe('signInPageUrl', () => {
  it('leva o caminho de volta para a página de entrar', () => {
    expect(signInPageUrl('/quadro')).toBe('/entrar?returnTo=%2Fquadro');
  });

  it('sem caminho de volta, é só a página de entrar', () => {
    expect(signInPageUrl(undefined)).toBe('/entrar');
    expect(signInPageUrl('/')).toBe('/entrar');
  });

  it('descarta destino de outro site', () => {
    expect(signInPageUrl('//evil.example')).toBe('/entrar');
  });
});
