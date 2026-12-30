import {
  fireEvent,
  type RenderResult,
  render,
  screen,
  within,
} from '@testing-library/react';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import {
  type FakePartnerApi,
  fakePartner,
  fakePartnerApi,
} from '@/shared/api/partner-api-fake';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';

import { PartnersScreen } from './partners-screen';

export const COMPANY = fakePartner({
  partnerId: 'p-1',
  name: 'Papelaria Aurora',
  description: 'Fornecedora de papel',
  extensionElements: { cnpj: '00.000.000/0001-00' },
});

export const ROLE = fakePartner({
  partnerId: 'p-2',
  type: 'role',
  name: 'Banco',
});

export interface RenderPartnersParams {
  /** O serviço simulado; sem ele, com uma empresa e um papel. */
  readonly api?: FakePartnerApi;
  /** O workspace ativo; com `null`, sem nenhum. */
  readonly workspaceId?: string | null;
  /** O que a pessoa pode no workspace; por padrão, só administrá-lo. */
  readonly permissions?: readonly string[];
}

export interface PartnersView extends RenderResult {
  readonly api: FakePartnerApi;
}

/** A tela "Parceiros" sobre o serviço `process` simulado e a sessão de quem administra o espaço. */
export function renderPartners({
  api = fakePartnerApi([COMPANY, ROLE]),
  workspaceId = TEST_WORKSPACE_ID,
  permissions = ['workspace:manage'],
}: RenderPartnersParams = {}): PartnersView {
  const view = render(
    <SessionProvider value={testSession(workspaceId, permissions)}>
      <ToastProvider>
        <SwitchGuardProvider>
          <PartnersScreen api={api} />
        </SwitchGuardProvider>
      </ToastProvider>
    </SessionProvider>,
  );
  return { ...view, api };
}

/** Clica no botão da tela e devolve a janela que ele abre. */
export async function openDialog(button: string): Promise<HTMLElement> {
  fireEvent.click(await screen.findByRole('button', { name: button }));
  return screen.findByRole('dialog');
}

export function fillIn(dialog: HTMLElement, label: string, value: string) {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

export function pressIn(dialog: HTMLElement, button: string) {
  fireEvent.click(within(dialog).getByRole('button', { name: button }));
}

/** As linhas da lista que está na tela, sem o cabeçalho, com o texto de cada célula de dado. */
export function listedPartners(): string[][] {
  const table = screen.getByRole('table', { name: 'Parceiros do espaço' });
  const [, ...rows] = within(table).getAllByRole('row');
  return rows.map((row) => {
    const cells = within(row).getAllByRole('cell').slice(0, 3);
    return cells.map((cell) => cell.textContent ?? '');
  });
}
