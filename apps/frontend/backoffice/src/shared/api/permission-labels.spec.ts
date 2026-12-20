import { permissionLabel } from './permission-labels';

describe('permissionLabel', () => {
  it.each([
    ['processes:publish', 'Publicar processos'],
    ['executions:manage', 'Gerenciar execuções'],
    ['executions:migrate', 'Migrar execuções'],
    ['processes:update', 'Alterar processos'],
  ])('dá a %s o nome de tela %s', (code, label) => {
    expect(permissionLabel(code)).toBe(label);
  });

  it('mostra um código desconhecido como veio', () => {
    expect(permissionLabel('reports:read')).toBe('reports:read');
  });
});
