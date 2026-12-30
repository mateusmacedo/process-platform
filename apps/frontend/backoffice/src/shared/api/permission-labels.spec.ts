import { permissionHint, permissionLabel } from './permission-labels';

describe('permissionLabel', () => {
  it.each([
    ['processes:publish', 'Publicar processos'],
    ['executions:manage', 'Gerenciar execuções'],
    ['executions:migrate', 'Migrar execuções'],
    ['processes:update', 'Alterar processos'],
    ['suggestions:read', 'Ver sugestões de outras pessoas'],
    ['suggestions:manage', 'Cancelar sugestões de outras pessoas'],
  ])('dá a %s o nome de tela %s', (code, label) => {
    expect(permissionLabel(code)).toBe(label);
  });

  it('mostra um código desconhecido como veio', () => {
    expect(permissionLabel('reports:read')).toBe('reports:read');
  });
});

describe('permissionHint', () => {
  it.each([
    ['suggestions:read', 'feitos por outras pessoas'],
    ['suggestions:manage', 'Pede também a permissão de vê-los'],
  ])('explica %s', (code, text) => {
    expect(permissionHint(code)).toContain(text);
  });

  it('não explica a permissão que o nome já diz', () => {
    expect(permissionHint('boards:read')).toBeUndefined();
  });
});
