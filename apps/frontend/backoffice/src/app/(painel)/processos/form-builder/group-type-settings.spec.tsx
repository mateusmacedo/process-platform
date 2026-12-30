import { fireEvent, render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import type { ConnectionData } from '@/shared/api/connection-contract';
import type { StepField } from '@/shared/process/fields';
import { testSession } from '@/shared/process/process-providers-test-kit';

import { ActivityChoicesProvider } from '../activity-choices-context';
import { reviewStepFields } from '../model/step-field-review';
import { CheckSettings } from './check-settings';
import {
  change,
  input,
  issueOf,
  openBuilder,
  renderSettings,
} from './form-builder-test-kit';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'block',
} as const;

function group(fields: StepField['fields']): StepField {
  return {
    id: 'partners',
    label: 'Sócios',
    type: 'group',
    required: false,
    fields,
  };
}

function text(id: string, label: string): StepField {
  return { id, label, type: 'text', required: false };
}

async function openGroup(fields: StepField['fields']) {
  await openBuilder({ fields: [group(fields)] });
  fireEvent.click(
    screen.getByRole('button', { name: 'Selecionar o campo Sócios' }),
  );
}

function renderRows(ratePerMinute: number) {
  const field = { ...text('cnpj', 'CNPJ'), check: CHECK };
  const [review] = reviewStepFields({
    fields: [field],
    issues: [],
    nodeId: 'step',
  });
  const connection = {
    connectionId: 'conn-1',
    workspaceId: 'w-1',
    name: 'Receita',
    type: 'http',
    destination: 'https://api.example.com',
    capacity: 1,
    ratePerMinute,
  } as ConnectionData;
  render(
    <SessionProvider value={testSession('w-1', ['workspace:manage'])}>
      <ActivityChoicesProvider
        value={{
          activities: { kind: 'ready', value: [] },
          connections: { kind: 'ready', value: [connection] },
        }}
      >
        <CheckSettings
          field={field}
          name="CNPJ"
          problems={review.check}
          others={0}
          inRows
          onChange={vi.fn()}
        />
      </ActivityChoicesProvider>
    </SessionProvider>,
  );
}

describe('tipos do subcampo no construtor', () => {
  it('dá o tipo dos itens Texto à lista e oferece texto longo', async () => {
    await openGroup([text('a', 'Itens')]);

    change({ name: 'Tipo do subcampo Itens', value: 'list' });
    expect(input('Tipo dos itens do campo Itens').value).toBe('text');

    change({ name: 'Tipo do subcampo Itens', value: 'long-text' });
    expect(input('Tipo do subcampo Itens').value).toBe('long-text');
    expect(screen.queryByLabelText('Tipo dos itens do campo Itens')).toBeNull();
  });

  it('pede as regras do arquivo do subcampo', async () => {
    await openGroup([text('a', 'Contrato')]);

    change({ name: 'Tipo do subcampo Contrato', value: 'file' });

    expect(input('Tamanho máximo em KB do campo Contrato')).toBeTruthy();
  });

  it('oferece a conferência e a condição de cada subcampo', async () => {
    await openGroup([text('a', 'Pessoa'), text('b', 'CNPJ')]);

    expect(
      screen.getByLabelText('Conferir o campo CNPJ numa API'),
    ).toBeTruthy();
    const conditions = screen.getAllByRole('radio', { name: 'Só quando...' });
    fireEvent.click(conditions.at(-1) as HTMLElement);
    const source = screen.getByLabelText<HTMLSelectElement>(
      'Campo que decide se CNPJ aparece',
    );
    expect(source.textContent).toContain('Pessoa');
  });

  it('aponta no subcampo a condição que cita uma opção que não existe', () => {
    const message = 'a condição cita a opção "X", que o campo "Pessoa" não tem';

    renderSettings({
      field: group([
        text('a', 'Pessoa'),
        { ...text('b', 'CNPJ'), visibleWhen: 'linha.pessoa == "X"' },
      ]),
      issues: [issueOf({ key: 'choice-option:step:b', message })],
    });

    expect(screen.getAllByText(message)).toHaveLength(1);
  });

  it.each([
    [3, false],
    [4, true],
  ])(
    'soma as conferências do topo e da linha: com %i no topo, o limite barra: %s',
    (top, barred) => {
      const before = Array.from({ length: top }, (_, index) => ({
        ...text(`t${index}`, `Topo ${index}`),
        check: CHECK,
      }));

      renderSettings({
        before,
        field: group([
          { ...text('a', 'Primeiro'), check: CHECK },
          text('b', 'Segundo'),
        ]),
      });

      const toggle = screen.getByLabelText<HTMLInputElement>(
        'Conferir o campo Segundo numa API',
      );
      expect(toggle.disabled).toBe(barred);
    },
  );
});

describe('conferência de subcampo e o limite da conexão', () => {
  it('avisa quando a conexão aceita menos conferências que as linhas', () => {
    renderRows(20);

    expect(
      screen.getByText(/Esta conexão aceita 20 conferências por minuto/),
    ).toBeTruthy();
  });

  it('não avisa quando cabem as 50 linhas', () => {
    renderRows(50);

    expect(screen.queryByText(/conferências por minuto/)).toBeNull();
  });
});
