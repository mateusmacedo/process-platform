/** O contrato "Estoque" dos specs da importação: o arquivo que a pessoa escolhe e o que o serviço lê dele. */
import type { JsonObject } from './records';

export const STOCK_TITLE = 'Estoque';
export const STOCK_VERSION = '1.4';
/** A versão do contrato em que a reserva ganha o campo `canal`. */
export const NEXT_STOCK_VERSION = '1.5';
export const NEW_FIELD = 'canal';

/** Uma operação do contrato, como o serviço a lê. */
export interface SampleOperation {
  readonly sourceKey: string;
  readonly name: string;
  readonly call: SampleHttpCall | SampleSoapCall;
  /** Os campos do pedido, com a estrutura de cada um e o lugar dele na chamada. */
  readonly request: Readonly<Record<string, SampleField>>;
  readonly response: Readonly<Record<string, JsonObject>>;
  readonly failure?: SampleFailure;
  /** O motivo de a operação não poder ser escolhida. */
  readonly refusal?: string;
}

export interface SampleHttpCall {
  readonly transport: 'http';
  readonly method: string;
  readonly path: string;
  readonly contentType?: string;
}

/** A chamada SOAP, com os elementos do vínculo prontos, menos os erros. */
export interface SampleSoapCall {
  readonly transport: 'soap';
  readonly summary: string;
  readonly binding: JsonObject;
}

export interface SampleField {
  readonly schema: JsonObject;
  /** Falta na chamada SOAP, em que o lugar vem nos elementos do vínculo. */
  readonly in?: 'path' | 'query' | 'header' | 'body';
}

export interface SampleFailure {
  /** O que distingue o erro: o estado da resposta ou o nome do `Fault`. */
  readonly key: string;
  /** Onde o vínculo diz que é este erro. */
  readonly place: JsonObject;
  readonly name: string;
  readonly errorCode: string;
}

const TEXT = { type: 'string' };
const NUMBER = { type: 'number' };
const JSON_BODY = 'application/json';

export const LOOKUP: SampleOperation = {
  sourceKey: 'GET /produtos/{produtoId}',
  name: 'Consultar produto',
  call: { transport: 'http', method: 'GET', path: '/produtos/{produtoId}' },
  request: { produtoId: { schema: TEXT, in: 'path' } },
  response: { nome: TEXT, disponivel: NUMBER },
};

export const RESERVE: SampleOperation = {
  sourceKey: 'POST /produtos/{produtoId}/reservas',
  name: 'Reservar produto',
  call: {
    transport: 'http',
    method: 'POST',
    path: '/produtos/{produtoId}/reservas',
    contentType: JSON_BODY,
  },
  request: {
    produtoId: { schema: TEXT, in: 'path' },
    quantidade: { schema: NUMBER, in: 'body' },
  },
  response: { reserva: TEXT },
  failure: {
    key: '409',
    place: { status: 409 },
    name: 'Reservar produto: Sem estoque',
    errorCode: 'reservar_produto_409',
  },
};

/** A operação com objeto e lista: o cliente e os itens vão no corpo, e os lotes voltam como lista simples. */
export const SEND_ORDER: SampleOperation = {
  sourceKey: 'POST /pedidos',
  name: 'Enviar pedido',
  call: {
    transport: 'http',
    method: 'POST',
    path: '/pedidos',
    contentType: JSON_BODY,
  },
  request: {
    cliente: {
      schema: { type: 'object', properties: { nome: TEXT } },
      in: 'body',
    },
    itens: {
      schema: {
        type: 'array',
        items: {
          type: 'object',
          properties: { produtoId: TEXT, quantidade: NUMBER },
        },
      },
      in: 'body',
    },
  },
  response: { pedido: TEXT, lotes: { type: 'array', items: TEXT } },
};

export const SEND_PHOTO: SampleOperation = {
  sourceKey: 'POST /produtos/{produtoId}/fotos',
  name: 'Enviar foto',
  call: {
    transport: 'http',
    method: 'POST',
    path: '/produtos/{produtoId}/fotos',
  },
  request: {},
  response: {},
  refusal:
    'O corpo do pedido não é um JSON. A chamada só envia JSON ou formulário simples.',
};

const RESERVE_WITH_CHANNEL: SampleOperation = {
  ...RESERVE,
  request: { ...RESERVE.request, [NEW_FIELD]: { schema: TEXT, in: 'body' } },
};

/** As operações de cada versão do contrato, na ordem do arquivo. */
export const STOCK_OPERATIONS: ReadonlyMap<string, readonly SampleOperation[]> =
  new Map([
    [STOCK_VERSION, [LOOKUP, RESERVE, SEND_ORDER, SEND_PHOTO]],
    [
      NEXT_STOCK_VERSION,
      [LOOKUP, RESERVE_WITH_CHANNEL, SEND_ORDER, SEND_PHOTO],
    ],
  ]);

/** Um arquivo que a pessoa escolhe na tela, no formato do `setInputFiles`. */
export interface SampleFile {
  readonly name: string;
  readonly mimeType: string;
  readonly buffer: Buffer;
}

function jsonFile(name: string, content: unknown): SampleFile {
  return {
    name,
    mimeType: 'application/json',
    buffer: Buffer.from(JSON.stringify(content)),
  };
}

/**
 * O contrato na versão pedida.
 *
 * NOTE: só o cabeçalho do OpenAPI; as operações vêm de `STOCK_OPERATIONS`, porque quem lê o arquivo de verdade é o
 * serviço, que tem os testes da leitura.
 */
export function stockContract(version = STOCK_VERSION): SampleFile {
  return jsonFile('estoque.json', {
    openapi: '3.0.3',
    info: { title: STOCK_TITLE, version },
    paths: {},
  });
}

/** A coleção do Postman do mesmo serviço, que guarda o caminho como alguém o chamou. */
export const STOCK_COLLECTION = jsonFile('estoque.postman_collection.json', {
  info: {
    name: STOCK_TITLE,
    schema:
      'https://schema.getpostman.com/json/collection/v2.1.0/collection.json',
  },
  item: [],
});

/** O contrato em Swagger 2.0, com as mesmas operações de `stockContract`. */
export const SWAGGER_CONTRACT = jsonFile('estoque-swagger.json', {
  swagger: '2.0',
  info: { title: STOCK_TITLE, version: STOCK_VERSION },
  paths: {},
});

/** Um contrato numa versão que o serviço reconhece e recusa. */
export const UNREAD_VERSION_CONTRACT = jsonFile('estoque-novo.json', {
  openapi: '3.2.0',
  info: { title: STOCK_TITLE, version: STOCK_VERSION },
});

export const BROKEN_CONTRACT: SampleFile = {
  name: 'estoque-quebrado.json',
  mimeType: 'application/json',
  buffer: Buffer.from('{"openapi": '),
};

export const ORDER_EXAMPLE = jsonFile('pedido.json', {
  numero: 'PED-1',
  total: 10,
});
/** A estrutura que o serviço tira de `ORDER_EXAMPLE`: os nomes e os tipos, sem os valores. */
export const ORDER_STRUCTURE = {
  type: 'object',
  properties: { numero: TEXT, total: NUMBER },
};
