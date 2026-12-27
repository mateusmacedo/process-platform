/** Os estados das partes da importação que o fluxo principal não alcança. */
import { fireEvent, render, screen } from '@testing-library/react';

import type { ConnectionData } from '@/shared/api/connection-contract';

import type { ChoiceReading } from '../../activity-choices';
import { ActivityChoicesProvider } from '../../activity-choices-context';
import { CONTRACT_DECLARATIONS } from '../../model/contracts-test-kit';
import type { OperationDeclaration } from '../../model/interfaces';
import { OperationTransport } from '../operation-transport';
import { ConnectionField } from './connection-field';
import { readContractFile } from './contract-file';
import { EnvelopeBox, envelopeText } from './envelope-box';
import { groupNotices } from './proposal-preview';

interface FieldParams {
  readonly connections: ChoiceReading<readonly ConnectionData[]>;
  readonly value?: string;
}

function renderField({ connections, value }: FieldParams) {
  const onChange = vi.fn();
  render(
    <ActivityChoicesProvider
      value={{ activities: { kind: 'ready', value: [] }, connections }}
    >
      <ConnectionField value={value} onChange={onChange} />
    </ActivityChoicesProvider>,
  );
  return onChange;
}

function operation(implementationRef: string): OperationDeclaration {
  return {
    id: 'op',
    name: 'Saldo',
    inMessageRef: 'm',
    errorRefs: [],
    implementationRef,
  };
}

describe('ConnectionField', () => {
  it('diz que ainda lê as conexões', () => {
    renderField({ connections: { kind: 'loading' } });

    expect(screen.getByText('Lendo as conexões…')).toBeDefined();
  });

  it('mostra a falha da leitura', () => {
    renderField({
      connections: { kind: 'failed', message: 'Sem rede.', retry: () => {} },
    });

    expect(screen.getByText('Sem rede.')).toBeDefined();
  });

  it('leva a criar a conexão quando o espaço não tem nenhuma', () => {
    renderField({ connections: { kind: 'ready', value: [] } });

    const link = screen.getByRole('link', { name: 'Criar conexão' });
    expect(link.getAttribute('href')).toBe('/administracao/conexoes');
  });

  it('mantém a conexão que não está na lista e deixa tirar', () => {
    const onChange = renderField({
      connections: { kind: 'ready', value: [] },
      value: 'con-velha',
    });

    fireEvent.change(screen.getByRole('combobox'), { target: { value: '' } });

    expect(screen.getByRole('option', { name: 'con-velha' })).toBeDefined();
    expect(onChange).toHaveBeenCalledWith(undefined);
  });
});

describe('OperationTransport', () => {
  it('mostra o elemento de cada parte na operação SOAP', () => {
    render(
      <OperationTransport
        declarations={CONTRACT_DECLARATIONS}
        operation={operation('Binding_saldo')}
      />,
    );

    expect(screen.getByText(/^Transporte: SOAP/)).toBeDefined();
    expect(screen.getAllByText(/no elemento/).length).toBeGreaterThan(0);
  });

  it('não mostra nada na operação escrita à mão', () => {
    const { container } = render(
      <OperationTransport
        declarations={CONTRACT_DECLARATIONS}
        operation={operation('nenhum')}
      />,
    );

    expect(container.textContent).toBe('');
  });
});

describe('readContractFile', () => {
  it('lê o WSDL na codificação que ele declara', async () => {
    const content = `<?xml version="1.0" encoding="ISO-8859-1"?><a n="ação"/>`;
    const bytes = Uint8Array.from(content, (letter) => letter.charCodeAt(0));

    expect(await readContractFile(new File([bytes], 'a.wsdl'))).toEqual({
      ok: true,
      content,
    });
  });

  it('diz quando o navegador não lê o arquivo', async () => {
    const file = new File(['x'], 'estoque.yaml');
    Object.defineProperty(file, 'arrayBuffer', {
      value: () => Promise.reject(new Error('negado')),
    });

    expect(await readContractFile(file)).toEqual({
      ok: false,
      message: 'Não foi possível ler o arquivo estoque.yaml.',
    });
  });
});

describe('envelopeText', () => {
  it('manda os valores vazios quando o exemplo não é JSON', () => {
    const text = envelopeText({ messageName: 'Pedido', example: '{' });

    expect(JSON.parse(text)).toEqual({ messageName: 'Pedido', values: {} });
  });
});

describe('groupNotices', () => {
  it('junta no arquivo o aviso que não é de operação nenhuma', () => {
    const notices = [{ code: 'server-ignored', path: '', message: 'Aviso.' }];
    const operations = [
      {
        sourceKey: 'GET /a',
        name: 'A',
        transport: 'http',
        summary: 'GET /a',
        refusal: null,
      },
    ];

    expect(groupNotices({ notices, operations })).toEqual([
      { title: 'Arquivo', notices },
    ]);
  });
});

describe('EnvelopeBox', () => {
  function copyWith(writeText: (text: string) => Promise<void>) {
    vi.stubGlobal('navigator', { clipboard: { writeText } });
    render(<EnvelopeBox messageName="Pedido" example='{"a":1}' />);
    fireEvent.click(screen.getByRole('button', { name: 'Copiar o envelope' }));
  }

  afterEach(() => vi.unstubAllGlobals());

  it('copia o envelope e avisa', async () => {
    const writeText = vi.fn(async (_text: string) => {});

    copyWith(writeText);

    expect(await screen.findByText('Envelope copiado.')).toBeDefined();
    expect(JSON.parse(writeText.mock.calls[0]?.[0] ?? '')).toEqual({
      messageName: 'Pedido',
      values: { a: 1 },
    });
  });

  it('diz quando o navegador nega a cópia', async () => {
    copyWith(async () => {
      throw new Error('negado');
    });

    expect(await screen.findByText(/Não foi possível copiar/)).toBeDefined();
  });
});
