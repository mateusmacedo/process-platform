import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { browserWouldAsk } from '@/core/session/leaving-test-kit';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { SchemaConversion } from '@/shared/api/schema-conversion-contract';

import { PURCHASE_ITEM } from '../model/item-structure-test-kit';
import { type ItemsScreenParams, openItems, press } from './items-tab-test-kit';

const IN_ITEM = 'Importar JSON Schema em pedido';
const AS_NEW_ITEM = 'Importar JSON Schema como item novo';
const SCHEMA = '{"type":"object"}';

const ORDER_CONVERSION: SchemaConversion = {
  structure: {
    type: 'object',
    properties: {
      situacao: { type: 'string', enum: ['aberto', 'pago'], title: 'Situação' },
      entrega: { type: 'object', properties: { rua: { type: 'string' } } },
      etiquetas: { type: 'array', items: { type: 'string' } },
    },
    required: ['situacao'],
  },
  collection: true,
  description: 'Pedido de compra',
  omissions: [
    {
      code: 'external-reference',
      path: 'entrega.cidade',
      message: 'O campo refere outro endereço e ficou de fora.',
    },
    {
      code: 'keywords-dropped',
      path: '',
      message: 'O arquivo tem regras que a estrutura não guarda.',
    },
  ],
};

function schemaFile(text = SCHEMA): File {
  return new File([text], 'pedido.json', { type: 'application/json' });
}

function choose(file: File): void {
  fireEvent.change(screen.getByLabelText('Arquivo JSON Schema'), {
    target: { files: [file] },
  });
}

function servedApi(conversion: SchemaConversion = ORDER_CONVERSION) {
  const processes = fakeProcessApi();
  processes.respondConversion(() => conversion);
  return processes;
}

interface ImportParams extends Partial<ItemsScreenParams> {
  readonly button?: string;
  readonly file?: File;
}

/** Abre a importação e escolhe o arquivo, sem esperar a resposta. */
function startImport(params: ImportParams = {}) {
  const { button = IN_ITEM, file = schemaFile(), ...rest } = params;
  const processes = rest.processes ?? servedApi();
  const seen = openItems({ items: [{ id: 'pedido' }], ...rest, processes });
  press(button);
  choose(file);
  return seen;
}

const findUseButton = () =>
  screen.findByRole('button', { name: 'Usar esta estrutura' });

describe('StructureImport: prévia', () => {
  it('mostra o que vai entrar, se é coleção e o que não coube, sem mudar o item', async () => {
    const seen = startImport();

    await findUseButton();
    const outline = screen.getByRole('list', {
      name: 'Estrutura que vai entrar',
    });
    expect(outline.textContent).toContain(
      'situacao (Situação): Opção de uma lista (aberto, pago), obrigatório',
    );
    expect(outline.textContent).toContain('entrega: Grupo de campos');
    expect(outline.textContent).toContain('rua: Texto');
    expect(outline.textContent).toContain(
      'etiquetas: Lista, cada item é Texto',
    );
    expect(screen.getByText(/É uma coleção: a raiz/)).toBeDefined();
    const omissions = within(
      screen.getByRole('list', { name: 'O que não coube' }),
    ).getAllByRole('listitem');
    expect(omissions.map((omission) => omission.textContent)).toEqual([
      'entrega.cidade: O campo refere outro endereço e ficou de fora.',
      'raiz do arquivo: O arquivo tem regras que a estrutura não guarda.',
    ]);
    expect(screen.queryByText(/já tem uma estrutura/)).toBeNull();
    expect(seen.keys).toEqual([]);
  });

  it('usa a estrutura num passo só do desfazer e volta o foco ao botão', async () => {
    const seen = startImport();

    fireEvent.click(await findUseButton());

    expect(seen.keys).toEqual([undefined]);
    expect(seen.declarations.itemDefinitions).toEqual([
      {
        id: 'pedido',
        structure: ORDER_CONVERSION.structure,
        collection: true,
        documentation: [{ text: 'Pedido de compra' }],
      },
    ]);
    expect(screen.queryByLabelText('Arquivo JSON Schema')).toBeNull();
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: IN_ITEM }),
    );
  });

  it('deixa de fora a descrição que a pessoa desmarca', async () => {
    const seen = startImport();

    await findUseButton();
    fireEvent.click(screen.getByLabelText(/Usar a descrição do arquivo/));
    press('Usar esta estrutura');

    expect(seen.declarations.itemDefinitions[0].documentation).toBeUndefined();
  });

  it('avisa que a estrutura do item será trocada e mantém a documentação dele', async () => {
    const documentation = [{ text: 'Do item' }];
    const seen = startImport({ items: [{ ...PURCHASE_ITEM, documentation }] });

    await findUseButton();
    expect(screen.getByText(/ela será trocada inteira/)).toBeDefined();
    press('Usar esta estrutura');

    expect(seen.declarations.itemDefinitions).toEqual([
      {
        id: 'pedido',
        structure: ORDER_CONVERSION.structure,
        collection: true,
        documentation,
      },
    ]);
  });

  it('cancela sem mudar nada', async () => {
    const seen = startImport();

    await findUseButton();
    press('Cancelar a importação');

    expect(seen.keys).toEqual([]);
    expect(screen.queryByText('O que não coube')).toBeNull();
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: IN_ITEM }),
    );
  });

  it('cria um item novo pela aba, com um passo só, e volta o foco ao botão', async () => {
    const seen = startImport({
      items: [],
      button: AS_NEW_ITEM,
      processes: servedApi({
        ...ORDER_CONVERSION,
        collection: false,
        description: null,
        omissions: [],
      }),
    });

    const use = await findUseButton();
    expect(screen.getByText(/Não é uma coleção/)).toBeDefined();
    expect(screen.getByText('Tudo o que o arquivo traz coube.')).toBeDefined();
    expect(screen.queryByLabelText(/Usar a descrição/)).toBeNull();
    fireEvent.click(use);

    expect(seen.keys).toEqual([undefined]);
    expect(seen.declarations.itemDefinitions).toEqual([
      {
        id: 'estrutura_1',
        structure: ORDER_CONVERSION.structure,
        collection: false,
      },
    ]);
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: AS_NEW_ITEM }),
    );
  });

  it('não oferece usar a estrutura quando nenhum campo coube', async () => {
    startImport({
      processes: servedApi({
        ...ORDER_CONVERSION,
        structure: { type: 'object', properties: {} },
      }),
    });

    expect(
      await screen.findByText('Nenhum campo do arquivo coube na estrutura.'),
    ).toBeDefined();
    expect(screen.getByText('O que não coube')).toBeDefined();
    expect(
      screen.queryByRole('button', { name: 'Usar esta estrutura' }),
    ).toBeNull();
  });
});

describe('StructureImport: recusa e falha', () => {
  it('mostra o motivo que o serviço deu para recusar o arquivo', async () => {
    const processes = servedApi();
    const title = 'O arquivo não é um JSON válido.';
    processes.failNext(
      'convertSchema',
      failed({
        kind: 'invalid',
        status: 400,
        problem: { type: 'invalid_input', title, status: 400 },
      }),
    );
    startImport({ processes });

    expect((await screen.findByRole('alert')).textContent).toBe(title);
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });

  it.each([
    [
      'falta permissão',
      { status: 403, code: 'forbidden' },
      'Você não tem permissão para fazer isso neste espaço.',
    ],
    [
      'o envio passa do que o painel aceita',
      { status: 413, code: 'payload_too_large' },
      'O arquivo é grande demais para enviar. Escolha um arquivo menor.',
    ],
  ])('diz que %s', async (_what, { status, code }, message) => {
    const processes = servedApi();
    processes.failNext(
      'convertSchema',
      failed({
        kind: 'unexpected',
        status,
        problem: { type: code, title: 'Refused', status },
      }),
    );
    startImport({ processes });

    expect((await screen.findByRole('alert')).textContent).toBe(message);
  });

  it('tenta de novo com o mesmo arquivo depois de uma falha de rede', async () => {
    const processes = servedApi();
    processes.failNext('convertSchema', failed({ kind: 'network' }));
    const convert = vi.spyOn(processes, 'convertSchema');
    startImport({ processes });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );
    await findUseButton();

    expect(convert.mock.calls.map(([sent]) => sent.schema)).toEqual([
      SCHEMA,
      SCHEMA,
    ]);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('recusa o arquivo grande demais sem mandar para o serviço', async () => {
    const processes = servedApi();
    startImport({ processes, file: schemaFile('x'.repeat(512_001)) });

    expect((await screen.findByRole('alert')).textContent).toContain(
      'mais de 512.000 caracteres',
    );
    expect(processes.calls).toEqual([]);
  });

  it('não mostra prévia de uma estrutura que a tela não entende', async () => {
    startImport({
      processes: servedApi({
        ...ORDER_CONVERSION,
        structure: { type: 'object', properties: { x: { type: 'null' } } },
      }),
    });

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O servidor deu uma resposta inesperada.',
    );
  });

  it('não chama o serviço sem espaço ativo', async () => {
    const processes = servedApi();
    startImport({ processes, workspaceId: null });

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(processes.calls).toEqual([]);
  });
});

describe('StructureImport: andamento', () => {
  it('avisa que está lendo e só mostra a resposta do último arquivo escolhido', async () => {
    const processes = servedApi();
    const answers: ((result: ApiResult<SchemaConversion>) => void)[] = [];
    const convert = vi.spyOn(processes, 'convertSchema').mockImplementation(
      () =>
        new Promise((resolve) => {
          answers.push(resolve);
        }),
    );
    startImport({ processes });
    expect(screen.getByText('Lendo o arquivo…')).toBeDefined();
    await waitFor(() => expect(convert).toHaveBeenCalledTimes(1));
    choose(schemaFile('{}'));
    await waitFor(() => expect(convert).toHaveBeenCalledTimes(2));

    await act(async () => answers[0](failed({ kind: 'network' })));
    expect(screen.queryByRole('alert')).toBeNull();
    expect(screen.getByText('Lendo o arquivo…')).toBeDefined();
    await act(async () => answers[1](succeeded(ORDER_CONVERSION)));

    expect(await findUseButton()).toBeDefined();
  });

  it('não oferece a importação a quem só lê', () => {
    openItems({ items: [PURCHASE_ITEM], readOnly: true });

    expect(screen.queryByRole('button', { name: /Importar/ })).toBeNull();
  });
});

describe('StructureImport: saída', () => {
  it('o arquivo escolhido avisa antes de se perder', async () => {
    openItems({ items: [{ id: 'pedido' }], processes: servedApi() });
    press(IN_ITEM);
    expect(browserWouldAsk()).toBe(false);

    choose(schemaFile());

    await findUseButton();
    expect(browserWouldAsk()).toBe(true);
  });
});
