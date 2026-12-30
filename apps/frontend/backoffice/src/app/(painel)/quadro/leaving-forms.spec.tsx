import { fireEvent, render, screen, within } from '@testing-library/react';

import {
  browserWouldAsk,
  expectAsksOnceClicked,
  expectAsksOnceFilled,
} from '@/core/session/leaving-test-kit';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { fakeAutomation } from '@/shared/api/automation-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { AutomationTestDialog } from './automacoes/automation-test-dialog';
import {
  fakeBoardDetails,
  renderAutomations,
  TEST_BOARD_ID,
} from './automacoes/automations-test-kit';
import { renderField } from './bindings/process-bindings-test-kit';
import { CardFieldInput } from './details/card-field-input';
import { RelationAddForm } from './details/relation-add-form';
import { CardTypeFieldForm } from './dialogs/card-type-field-form';
import { openLaneMenu } from './lane-screen-test-kit';
import {
  openServiceCard,
  renderServiceWorkspace,
  serviceWith,
} from './service-screen-test-kit';

async function openBoard(): Promise<void> {
  renderServiceWorkspace({
    service: serviceWith({
      id: 'b-1',
      name: 'Quadro principal',
      codePrefix: 'QD',
      columns: [
        {
          id: 'c-1',
          name: 'A fazer',
          cards: [
            { id: 'x', title: 'Contrato', number: 1 },
            { id: 'y', title: 'Minuta', number: 2 },
          ],
        },
      ],
    }),
  });
  await screen.findByRole('region', { name: 'A fazer' });
}

async function openCardPanel(): Promise<HTMLElement> {
  await openBoard();
  return openServiceCard('Contrato');
}

async function openDialogFrom(button: string): Promise<HTMLElement> {
  fireEvent.click(await screen.findByRole('button', { name: button }));
  return screen.findByRole('dialog', { name: button });
}

describe('formulários do quadro avisam antes de se perder', () => {
  beforeEach(() => window.history.replaceState(null, '', '/quadro'));

  afterEach(() => localStorage.clear());

  it('novo card', async () => {
    await openBoard();
    const lane = screen.getByRole('region', { name: 'A fazer' });
    fireEvent.click(
      within(lane).getByRole('button', { name: 'Adicionar card' }),
    );

    expectAsksOnceFilled(
      within(lane).getByRole('textbox', {
        name: 'Título do novo card em A fazer',
      }),
      'Rascunho',
    );
  });

  it('nova coluna', async () => {
    await openBoard();
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar coluna' }));

    expectAsksOnceFilled(
      screen.getByRole('textbox', { name: 'Nome da nova coluna' }),
      'Revisão',
    );
  });

  it('título do card aberto, que grava a cada tecla', async () => {
    const panel = await openCardPanel();

    expectAsksOnceFilled(
      within(panel).getByLabelText('Título'),
      'Contrato revisado',
    );
  });

  it('comentário do card', async () => {
    const panel = await openCardPanel();

    expectAsksOnceFilled(
      within(panel).getByLabelText('Novo comentário'),
      'Falta a assinatura',
    );
  });

  it('link anexado ao card', async () => {
    const panel = await openCardPanel();

    expectAsksOnceFilled(
      within(panel).getByLabelText('Endereço do link'),
      'https://exemplo.com/minuta',
    );
  });

  it('bloqueador do card', async () => {
    const panel = await openCardPanel();

    expectAsksOnceFilled(within(panel).getByLabelText('Novo bloqueador'), 'y');
  });

  it('item novo do checklist', async () => {
    const panel = await openCardPanel();

    fireEvent.click(
      within(panel).getByRole('button', { name: 'Adicionar item' }),
    );

    expectAsksOnceFilled(
      within(panel).getByRole('textbox', {
        name: 'Texto do novo item do checklist',
      }),
      'Conferir anexos',
    );
  });

  it('etiqueta nova no card', async () => {
    const panel = await openCardPanel();

    expectAsksOnceFilled(
      within(panel).getByRole('textbox', { name: 'Nome da nova etiqueta' }),
      'Urgente',
    );
  });

  it('novo quadro', async () => {
    await openBoard();
    const dialog = await openDialogFrom('Novo quadro');

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do quadro'),
      'Contratos',
    );
  });

  it('configuração do quadro', async () => {
    await openBoard();
    const dialog = await openDialogFrom('Configurar quadro');

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do quadro'),
      'Contratos',
    );
  });

  it('limite de cards da coluna', async () => {
    await openBoard();
    openLaneMenu({ laneName: 'A fazer', item: 'Limite de cards' });
    const dialog = await screen.findByRole('dialog', {
      name: 'Limite da coluna A fazer',
    });

    expectAsksOnceFilled(within(dialog).getByLabelText('Máximo de cards'), '3');
  });

  it('nova automação', async () => {
    renderAutomations();
    const dialog = await openDialogFrom('Nova automação');

    expectAsksOnceFilled(
      await within(dialog).findByLabelText('Nome'),
      'Avisar atraso',
    );
  });

  it('teste a seco de uma automação', () => {
    render(
      <SwitchGuardProvider>
        <PanelApiProvider value={{} as PanelApi}>
          <AutomationTestDialog
            automation={fakeAutomation()}
            board={fakeBoardDetails()}
            boardId={TEST_BOARD_ID}
            onClose={vi.fn()}
            workspaceId="w-1"
          />
        </PanelApiProvider>
      </SwitchGuardProvider>,
    );

    expectAsksOnceClicked(
      screen.getByLabelText('O cartão de exemplo tem cartão pai'),
    );
  });

  it('campo de um tipo de card', () => {
    render(
      <SwitchGuardProvider>
        <CardTypeFieldForm
          busy={false}
          onCancel={vi.fn()}
          onSubmit={vi.fn()}
          refusals={{}}
        />
      </SwitchGuardProvider>,
    );

    expectAsksOnceFilled(screen.getByLabelText('Rótulo'), 'Nota fiscal');
  });

  it('valor de um campo do card ainda não gravado', () => {
    render(
      <SwitchGuardProvider>
        <CardFieldInput
          field={{
            name: 'nf',
            title: 'Nota fiscal',
            type: 'string',
            required: false,
          }}
          onSave={vi.fn()}
          value="NF-1"
        />
      </SwitchGuardProvider>,
    );

    expectAsksOnceFilled(screen.getByLabelText('Nota fiscal'), 'NF-2');
  });

  it('card escolhido para uma relação', async () => {
    const related = {
      cards: async () => ({
        ok: true as const,
        cards: [{ id: 'c-9', title: 'Aditivo', number: 9 }],
      }),
    } as unknown as Parameters<typeof RelationAddForm>[0]['related'];
    render(
      <SwitchGuardProvider>
        <RelationAddForm
          boards={
            [{ id: 'b-2', name: 'Compras' }] as unknown as Parameters<
              typeof RelationAddForm
            >[0]['boards']
          }
          onAdd={vi.fn()}
          related={related}
          takenKeys={new Set()}
        />
      </SwitchGuardProvider>,
    );
    fireEvent.change(screen.getByLabelText('Outro quadro'), {
      target: { value: 'b-2' },
    });

    expectAsksOnceFilled(await screen.findByLabelText('Card'), 'c-9');
  });

  it('vínculo de um processo em rascunho', async () => {
    renderField();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Vincular processo' }),
    );
    const column = await screen.findByLabelText<HTMLSelectElement>(/Coluna/);
    const other = Array.from(column.options).find(
      (option) => option.value !== '' && option.value !== column.value,
    );

    expectAsksOnceFilled(column, other?.value ?? '');
  });

  it('rascunho desfeito deixa de pedir confirmação', async () => {
    const panel = await openCardPanel();
    const field = within(panel).getByLabelText('Novo comentário');
    fireEvent.change(field, { target: { value: 'x' } });
    expect(browserWouldAsk()).toBe(true);

    fireEvent.change(field, { target: { value: '' } });

    expect(browserWouldAsk()).toBe(false);
  });
});
