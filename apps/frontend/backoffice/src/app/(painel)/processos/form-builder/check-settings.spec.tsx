import { fireEvent, render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import type { ConnectionData } from '@/shared/api/connection-contract';
import type { StepField } from '@/shared/process/fields';
import { testSession } from '@/shared/process/process-providers-test-kit';

import type { ChoiceReading } from '../activity-choices';
import { ActivityChoicesProvider } from '../activity-choices-context';
import { reviewStepFields } from '../model/step-field-review';
import type { StepFieldPatch } from '../model/step-fields';
import { CheckSettings } from './check-settings';
import { renderSettings } from './form-builder-test-kit';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'allow',
} as const;

const PLAIN: StepField = {
  id: 'cnpj',
  label: 'CNPJ',
  type: 'text',
  required: false,
};

function connection(
  connectionId: string,
  type: ConnectionData['type'],
): ConnectionData {
  return {
    connectionId,
    workspaceId: 'w-1',
    name: `Conexão ${connectionId}`,
    type,
    destination: 'https://api.example.com',
    capacity: 1,
    ratePerMinute: 60,
  } as ConnectionData;
}

const READY: ChoiceReading<readonly ConnectionData[]> = {
  kind: 'ready',
  value: [connection('conn-1', 'http'), connection('conn-2', 'email')],
};

interface OpenParams {
  readonly field?: StepField;
  readonly others?: number;
  readonly connections?: ChoiceReading<readonly ConnectionData[]>;
  readonly permissions?: readonly string[];
}

function open({
  field = PLAIN,
  others = 0,
  connections = READY,
  permissions = ['workspace:manage'],
}: OpenParams = {}) {
  const onChange = vi.fn<(patch: StepFieldPatch) => void>();
  const [review] = reviewStepFields({
    fields: [field],
    issues: [],
    nodeId: 'step',
  });
  render(
    <SessionProvider value={testSession('w-1', permissions)}>
      <ActivityChoicesProvider
        value={{ activities: { kind: 'ready', value: [] }, connections }}
      >
        <CheckSettings
          field={field}
          name="CNPJ"
          problems={review.check}
          others={others}
          onChange={onChange}
        />
      </ActivityChoicesProvider>
    </SessionProvider>,
  );
  return onChange;
}

const toggle = () => screen.getByLabelText('Conferir o campo CNPJ numa API');

describe('CheckSettings', () => {
  it('liga a conferência sem conexão, caminho nem mensagem, concluindo por padrão', () => {
    const onChange = open();

    fireEvent.click(toggle());

    expect(onChange).toHaveBeenCalledWith(
      {
        check: {
          connectionId: '',
          path: '',
          message: '',
          whenUnavailable: 'allow',
        },
      },
      { discrete: true },
    );
  });

  it('desliga a conferência', () => {
    const onChange = open({ field: { ...PLAIN, check: CHECK } });

    fireEvent.click(toggle());

    expect(onChange).toHaveBeenCalledWith(
      { check: undefined },
      { discrete: true },
    );
  });

  it('oferece só as conexões HTTP e grava cada escolha', () => {
    const onChange = open({ field: { ...PLAIN, check: CHECK } });
    const select = screen.getByLabelText('Conexão que confere o campo CNPJ');

    expect(select.textContent).toContain('Conexão conn-1');
    expect(select.textContent).not.toContain('Conexão conn-2');
    fireEvent.change(
      screen.getByLabelText('Caminho da conferência do campo CNPJ'),
      { target: { value: '/x/{valor}' } },
    );
    fireEvent.change(
      screen.getByLabelText('Mensagem de recusa do campo CNPJ'),
      { target: { value: 'Outro' } },
    );
    fireEvent.change(
      screen.getByLabelText('Quando a API não responder, no campo CNPJ'),
      { target: { value: 'block' } },
    );

    expect(onChange.mock.calls.map(([patch]) => patch.check)).toEqual([
      { ...CHECK, path: '/x/{valor}' },
      { ...CHECK, message: 'Outro' },
      { ...CHECK, whenUnavailable: 'block' },
    ]);
  });

  it('troca a conexão e mostra a que não está na lista', () => {
    const onChange = open({
      field: { ...PLAIN, check: { ...CHECK, connectionId: 'sumida' } },
    });
    const select = screen.getByLabelText('Conexão que confere o campo CNPJ');

    expect(select.textContent).toContain('sumida');
    fireEvent.change(select, { target: { value: 'conn-1' } });

    expect(onChange).toHaveBeenCalledWith({ check: CHECK }, { discrete: true });
  });

  it('diz o motivo quando o campo ligado passa do limite', () => {
    const fields = ['a', 'b', 'c', 'd', 'e', 'f'].map((id) => ({
      ...PLAIN,
      id,
      check: CHECK,
    }));
    const excess = reviewStepFields({ fields, issues: [], nodeId: 'step' })[5];

    render(
      <CheckSettings
        field={excess.field}
        name="CNPJ"
        problems={excess.check}
        others={5}
        onChange={vi.fn()}
      />,
    );

    expect(screen.getByText(/que é o máximo/)).toBeTruthy();
    expect((toggle() as HTMLInputElement).disabled).toBe(false);
  });

  it('aponta o que falta na conferência', () => {
    open({
      field: {
        ...PLAIN,
        check: {
          connectionId: '',
          path: 'cnpj',
          message: '',
          whenUnavailable: 'allow',
        },
      },
    });

    expect(screen.getByText(/Escolha a conexão que confere/)).toBeTruthy();
    expect(screen.getByText(/Comece com "\/"/)).toBeTruthy();
    expect(screen.getByText(/Escreva o que mostrar/)).toBeTruthy();
  });

  it('não liga o sexto campo conferido e diz o motivo', () => {
    open({ others: 5 });

    expect((toggle() as HTMLInputElement).disabled).toBe(true);
    expect(screen.getByText(/que é o máximo/)).toBeTruthy();
  });

  it('mostra a leitura das conexões em andamento', () => {
    open({
      field: { ...PLAIN, check: CHECK },
      connections: { kind: 'loading' },
    });

    expect(screen.getByText('Carregando as conexões…')).toBeTruthy();
  });

  it('na falha da leitura, deixa ler de novo', () => {
    const retry = vi.fn();
    open({
      field: { ...PLAIN, check: CHECK },
      connections: { kind: 'failed', message: 'Sem rede.', retry },
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Ler as conexões de novo' }),
    );

    expect(retry).toHaveBeenCalled();
  });

  it.each([
    [['workspace:manage'], true],
    [['processes:read'], false],
  ])(
    'sem conexão HTTP, com as permissões %j, o link é %s',
    (permissions, linked) => {
      open({
        field: { ...PLAIN, check: { ...CHECK, connectionId: '' } },
        connections: { kind: 'ready', value: [] },
        permissions,
      });

      expect(screen.getByText(/Nenhuma conexão HTTP/)).toBeTruthy();
      expect(screen.queryByRole('link', { name: 'Conexões' }) !== null).toBe(
        linked,
      );
    },
  );
});

describe('FieldSettings e a conferência por API', () => {
  it.each([
    ['text', 'human-task', true],
    ['number', 'human-task', false],
    ['text', 'automated-task', false],
  ] as const)(
    'no campo %s do bloco %s, a opção aparece: %s',
    (type, kind, shown) => {
      renderSettings({ field: { ...PLAIN, type }, kind });

      const option = screen.queryByLabelText('Conferir o campo CNPJ numa API');

      expect(option !== null).toBe(shown);
    },
  );
});
