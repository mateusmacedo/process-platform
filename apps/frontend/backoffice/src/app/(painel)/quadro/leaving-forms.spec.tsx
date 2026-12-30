import { fireEvent, render, screen, within } from '@testing-library/react';

import {
  ASKS_ONLY_AFTER,
  askingAroundClick,
  askingAroundFilling,
  browserWouldAsk,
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

    expect(
      askingAroundFilling(
        within(lane).getByRole('textbox', {
          name: 'Título do novo card em A fazer',
        }),
        'Rascunho',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('nova coluna', async () => {
    await openBoard();
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar coluna' }));

    expect(
      askingAroundFilling(
        screen.getByRole('textbox', { name: 'Nome da nova coluna' }),
        'Revisão',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('título do card aberto, que grava a cada tecla', async () => {
    const panel = await openCardPanel();

    expect(
      askingAroundFilling(
        within(panel).getByLabelText('Título'),
        'Contrato revisado',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('comentário do card', async () => {
    const panel = await openCardPanel();

    expect(
      askingAroundFilling(
        within(panel).getByLabelText('Novo comentário'),
        'Falta a assinatura',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('link anexado ao card', async () => {
    const panel = await openCardPanel();

    expect(
      askingAroundFilling(
        within(panel).getByLabelText('Endereço do link'),
        'https://exemplo.com/minuta',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('bloqueador do card', async () => {
    const panel = await openCardPanel();

    expect(
      askingAroundFilling(within(panel).getByLabelText('Novo bloqueador'), 'y'),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('item novo do checklist', async () => {
    const panel = await openCardPanel();

    fireEvent.click(
      within(panel).getByRole('button', { name: 'Adicionar item' }),
    );

    expect(
      askingAroundFilling(
        within(panel).getByRole('textbox', {
          name: 'Texto do novo item do checklist',
        }),
        'Conferir anexos',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('etiqueta nova no card', async () => {
    const panel = await openCardPanel();

    expect(
      askingAroundFilling(
        within(panel).getByRole('textbox', { name: 'Nome da nova etiqueta' }),
        'Urgente',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('novo quadro', async () => {
    await openBoard();
    const dialog = await openDialogFrom('Novo quadro');

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('Nome do quadro'),
        'Contratos',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('configuração do quadro', async () => {
    await openBoard();
    const dialog = await openDialogFrom('Configurar quadro');

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('Nome do quadro'),
        'Contratos',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('limite de cards da coluna', async () => {
    await openBoard();
    openLaneMenu({ laneName: 'A fazer', item: 'Limite de cards' });
    const dialog = await screen.findByRole('dialog', {
      name: 'Limite da coluna A fazer',
    });

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('Máximo de cards'),
        '3',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('nova automação', async () => {
    renderAutomations();
    const dialog = await openDialogFrom('Nova automação');

    expect(
      askingAroundFilling(
        await within(dialog).findByLabelText('Nome'),
        'Avisar atraso',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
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

    expect(
      askingAroundClick(
        screen.getByLabelText('O cartão de exemplo tem cartão pai'),
      ),
    ).toEqual(ASKS_ONLY_AFTER);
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

    expect(
      askingAroundFilling(screen.getByLabelText('Rótulo'), 'Nota fiscal'),
    ).toEqual(ASKS_ONLY_AFTER);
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

    expect(
      askingAroundFilling(screen.getByLabelText('Nota fiscal'), 'NF-2'),
    ).toEqual(ASKS_ONLY_AFTER);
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

    expect(
      askingAroundFilling(await screen.findByLabelText('Card'), 'c-9'),
    ).toEqual(ASKS_ONLY_AFTER);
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

    expect(askingAroundFilling(column, other?.value ?? '')).toEqual(
      ASKS_ONLY_AFTER,
    );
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
