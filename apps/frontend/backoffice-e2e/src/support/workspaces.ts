import { expect, type Page } from '@playwright/test';

import { type BffSessionBody, E2E_WORKSPACE } from './session-test';
import { openUserMenuItem } from './user-menu';

/** O segundo espaço de trabalho do e2e, para os testes de troca. */
export const SECOND_WORKSPACE = {
  id: 'ws-e2e-2',
  name: 'Segundo espaço do e2e',
};

const PARSING_ORIGIN = 'http://painel.invalid';

/**
 * O endereço de uma tela do painel com o espaço em uso.
 *
 * WHY: o painel escreve o parâmetro com `searchParams.set`, que põe o `espaco` no fim e reserializa a query inteira;
 * o mesmo algoritmo aqui faz a codificação bater.
 */
export function inWorkspace(
  href: string,
  workspaceId: string = E2E_WORKSPACE.id,
): string {
  const url = new URL(href, PARSING_ORIGIN);
  url.searchParams.set('espaco', workspaceId);
  return `${url.pathname}${url.search}`;
}

/** A mesma sessão, com o segundo espaço e estas permissões nele. */
export function withSecondWorkspace(
  session: BffSessionBody,
  permissions: readonly string[],
): BffSessionBody {
  return {
    ...session,
    workspaces: [
      ...session.workspaces,
      { ...SECOND_WORKSPACE, permissions: [...permissions] },
    ],
  };
}

/** Os espaços de cada chamada da página à API dos serviços, na ordem. */
export function workspacesCalled(page: Page): string[] {
  const workspaces: string[] = [];
  page.on('request', (request) => {
    const { pathname } = new URL(request.url());
    const found = /^\/panel-api\/v1\/workspaces\/([^/]+)\//.exec(pathname);
    if (found !== null) {
      workspaces.push(found[1]);
    }
  });
  return workspaces;
}

/** Abre o diálogo de troca pelo menu do usuário e o devolve. */
export async function openWorkspaceDialog(page: Page) {
  await openUserMenuItem(page, 'Trocar de espaço');
  const dialog = page.getByRole('dialog', { name: 'Trocar de espaço' });
  await expect(dialog).toBeVisible();
  return dialog;
}

/**
 * Troca o espaço pelo menu do usuário e espera o rodapé mostrar o novo.
 *
 * NOTE: o nome do botão de um espaço começa pelo nome dele; o do espaço em uso ainda leva o selo "Em uso".
 */
export async function switchWorkspace(page: Page, to: string) {
  const dialog = await openWorkspaceDialog(page);
  await dialog.getByRole('button', { name: new RegExp(`^${to}`) }).click();
  await expectActiveWorkspace(page, to);
}

/** O rodapé diz em qual espaço a pessoa está. */
export async function expectActiveWorkspace(page: Page, name: string) {
  await expect(page.getByRole('contentinfo')).toContainText(`Espaço: ${name}`);
}
