import { switchTarget } from './switch-target';

describe('switchTarget', () => {
  it.each([
    ['/quadro', '?quadro=b-1&card=CP-1&espaco=w-1', '/quadro?espaco=w-2'],
    [
      '/quadro/automacoes',
      '?quadro=b-1&espaco=w-1',
      '/quadro/automacoes?espaco=w-2',
    ],
    ['/processos', '?processo=p-1&espaco=w-1', '/processos?espaco=w-2'],
    [
      '/processos/execucao',
      '?run=run-1&espaco=w-1',
      '/processos/execucao?espaco=w-2',
    ],
    ['/processos/tarefas', '?espaco=w-1', '/processos/tarefas?espaco=w-2'],
    ['/processos/migracoes', '', '/processos/migracoes?espaco=w-2'],
    [
      '/administracao/conexoes',
      '?espaco=w-1',
      '/administracao/conexoes?espaco=w-2',
    ],
  ])('de %s%s leva à raiz da seção no espaço novo', (pathname, search, to) => {
    expect(switchTarget({ pathname, search, workspaceId: 'w-2' })).toBe(to);
  });

  it('na tela de um espaço administrado, mantém o espaço que ela mostra', () => {
    const target = switchTarget({
      pathname: '/administracao/espacos/espaco',
      search: '?id=w-9&espaco=w-1',
      workspaceId: 'w-2',
    });

    expect(target).toBe('/administracao/espacos/espaco?id=w-9&espaco=w-2');
  });

  it('da página sem acesso, vai para o início no espaço novo', () => {
    const target = switchTarget({
      pathname: '/sem-acesso',
      search: '',
      workspaceId: 'w-2',
    });

    expect(target).toBe('/?espaco=w-2');
  });

  it('numa rota fora do menu, fica nela sem a query do espaço anterior', () => {
    const target = switchTarget({
      pathname: '/perfil',
      search: '?aba=x&espaco=w-1',
      workspaceId: 'w-2',
    });

    expect(target).toBe('/perfil?espaco=w-2');
  });
});
