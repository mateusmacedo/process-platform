/** O WSDL "Estoque" dos specs da importação: o arquivo que a pessoa escolhe e a operação que o serviço lê dele. */
import {
  type SampleFile,
  type SampleOperation,
  STOCK_TITLE,
} from './contract-samples';
import type { JsonObject } from './records';

const NAMESPACE = 'urn:process-platform:estoque';
const ACTION = `${NAMESPACE}/ConfirmarPedido`;

/**
 * NOTE: só o cabeçalho do WSDL; a operação vem de `CONFIRM_ORDER`, porque quem lê o arquivo de verdade é o serviço,
 * que tem os testes da leitura.
 */
export const STOCK_WSDL: SampleFile = {
  name: 'estoque.wsdl',
  mimeType: 'text/xml',
  buffer: Buffer.from(
    `<definitions name="${STOCK_TITLE}" xmlns="http://schemas.xmlsoap.org/wsdl/"/>`,
  ),
};

function element(name: string): JsonObject {
  return { name, namespace: NAMESPACE };
}

function part(path: string, name: string): JsonObject {
  return { path, element: element(name) };
}

export const CONFIRM_ORDER: SampleOperation = {
  sourceKey: 'EstoqueSoap.ConfirmarPedido',
  name: 'ConfirmarPedido',
  call: {
    transport: 'soap',
    summary: `SOAP 1.1 ${ACTION}`,
    binding: {
      version: '1.1',
      action: ACTION,
      input: {
        element: element('ConfirmarPedido'),
        parts: [part('Cliente', 'Cliente'), part('Cliente.Nome', 'Nome')],
      },
      output: {
        element: element('PedidoConfirmado'),
        parts: [part('Numero', 'Numero')],
      },
    },
  },
  request: {
    Cliente: {
      schema: { type: 'object', properties: { Nome: { type: 'string' } } },
    },
  },
  response: { Numero: { type: 'string' } },
  failure: {
    key: 'ProdutoSemEstoque',
    place: { element: element('ProdutoSemEstoque') },
    name: 'ConfirmarPedido: ProdutoSemEstoque',
    errorCode: 'confirmarpedido_produtosemestoque',
  },
};
