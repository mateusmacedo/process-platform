import { ServiceRefusal } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import { type ContractSource, proposalOf } from './contract-proposal';
import {
  ORDER_STRUCTURE,
  type SampleOperation,
  STOCK_OPERATIONS,
  STOCK_VERSION,
} from './contract-samples';
import { CONFIRM_ORDER } from './contract-soap-samples';
import type { JsonObject } from './records';
import {
  bodyOf,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
  textOf,
} from './request';

const OK = 200;
const BAD_REQUEST = 400;
const JSON_EXAMPLE = 'json-example';
const EXTENSION = /\.json$/;
const READ_OPENAPI = /^3\.[01](\.|$)/;
const WSDL_ROOT = /^<definitions name="([^"]+)"/;

const SERVER_IGNORED = {
  code: 'server-ignored',
  path: '',
  message:
    'O endereço do servidor no arquivo não é usado: a conexão diz o destino. Se ele tem um caminho, como /v1, ponha-o na conexão.',
};

interface Refusal {
  readonly code: string;
  readonly message: string;
}

const NOT_READABLE: Refusal = {
  code: 'contract_not_readable',
  message:
    'O arquivo não é um JSON nem um YAML válido: confira a linha 1, coluna 13.',
};
const UNREAD_VERSION: Refusal = {
  code: 'contract_format_not_supported',
  message:
    'O arquivo usa outra versão do OpenAPI. Exporte o contrato em OpenAPI 3.0 ou 3.1.',
};
const UNKNOWN_FORMAT: Refusal = {
  code: 'contract_format_unknown',
  message:
    'O formato do arquivo não foi reconhecido. Traga um OpenAPI 3, um Swagger 2.0, um WSDL 1.1 ou uma coleção do Postman 2.0 ou 2.1. Para um JSON de exemplo, escolha "Exemplo de JSON".',
};
const MISSING_CHOICE: Refusal = {
  code: 'contract_selection_invalid',
  message:
    'Uma das operações escolhidas não está no arquivo. Leia o arquivo de novo.',
};

function refuse({ code, message }: Refusal): never {
  throw new ServiceRefusal({ status: BAD_REQUEST, code, message });
}

function recordOf(value: unknown): JsonObject {
  return typeof value === 'object' && value !== null
    ? (value as JsonObject)
    : {};
}

function parsedFile(content: string): JsonObject {
  try {
    return recordOf(JSON.parse(content));
  } catch {
    return refuse(NOT_READABLE);
  }
}

function sourceOf(content: string): ContractSource {
  const title = WSDL_ROOT.exec(content)?.[1];
  return title === undefined
    ? sourceOfJson(parsedFile(content))
    : { format: 'wsdl', title, version: null };
}

function sourceOfJson(file: JsonObject): ContractSource {
  const info = recordOf(file.info);
  const title = String(info.title);
  const version = String(info.version);
  if (file.swagger !== undefined) {
    return { format: 'swagger', title, version };
  }
  if (file.openapi !== undefined) {
    return READ_OPENAPI.test(String(file.openapi))
      ? { format: 'openapi', title, version }
      : refuse(UNREAD_VERSION);
  }
  if (file.item !== undefined) {
    return { format: 'postman', title: String(info.name), version: null };
  }
  return refuse(UNKNOWN_FORMAT);
}

function operationsOf(source: ContractSource): readonly SampleOperation[] {
  if (source.format === 'wsdl') {
    return [CONFIRM_ORDER];
  }
  return STOCK_OPERATIONS.get(source.version ?? STOCK_VERSION) ?? [];
}

function listedOperation(operation: SampleOperation): JsonObject {
  const { sourceKey, name, call, refusal } = operation;
  return {
    sourceKey,
    name,
    transport: call.transport,
    summary: call.transport === 'soap' ? call.summary : sourceKey,
    refusal: refusal ?? null,
  };
}

interface OperationChoice {
  readonly source: ContractSource;
  /** As chaves das operações escolhidas. */
  readonly chosen: readonly string[];
}

function chosenOperations({
  source,
  chosen,
}: OperationChoice): readonly SampleOperation[] {
  const keys = new Set(chosen);
  const found = operationsOf(source).filter(
    ({ sourceKey, refusal }) => keys.has(sourceKey) && refusal === undefined,
  );
  return found.length === keys.size ? found : refuse(MISSING_CHOICE);
}

/** O exemplo de JSON não tem operações: a proposta, só com a mensagem, vem na primeira chamada. */
function readExample(fileName: string): JsonObject {
  const title = fileName.replace(EXTENSION, '');
  return {
    source: { format: JSON_EXAMPLE, title, version: null },
    operations: [],
    declarations: {
      itemDefinitions: [{ id: 'item-1', structure: ORDER_STRUCTURE }],
      messages: [{ id: 'message-1', name: title, itemRef: 'item-1' }],
    },
    notices: [
      {
        code: 'value-dropped',
        path: '',
        message:
          'Do exemplo só entraram os nomes e os tipos dos campos; nenhum valor foi guardado.',
      },
    ],
  };
}

interface ContractFile {
  readonly content: string;
  /** As chaves das operações escolhidas; vazia, a resposta é a lista delas. */
  readonly chosen: readonly string[];
}

function readContractFile({ content, chosen }: ContractFile): JsonObject {
  const source = sourceOf(content);
  if (chosen.length === 0) {
    const operations = operationsOf(source).map(listedOperation);
    return { source, operations, declarations: null, notices: [] };
  }
  const operations = chosenOperations({ source, chosen });
  return {
    source,
    operations: [],
    declarations: proposalOf({ source, operations }),
    notices: [SERVER_IGNORED],
  };
}

/**
 * A leitura do contrato "Estoque" em qualquer arquivo com o cabeçalho de um formato aceito.
 *
 * NOTE: a leitura do arquivo e os avisos de cada operação são do serviço, que tem os testes deles; aqui importa o que a
 * tela faz com a resposta. O limite de tamanho e o de operações não são simulados.
 */
function readContract(request: ProcessRequest): ServiceAnswer {
  processOfPath(request);
  const body = bodyOf(request);
  if (body.kind === JSON_EXAMPLE) {
    const fileName = textOf({ body, key: 'fileName' }) ?? '';
    return { status: OK, body: readExample(fileName) };
  }
  const content = textOf({ body, key: 'content' }) ?? '';
  const chosen = Array.isArray(body.operations)
    ? body.operations.map(String)
    : [];
  return { status: OK, body: readContractFile({ content, chosen }) };
}

export const CONTRACT_READING_HANDLERS: ProcessHandlers = {
  'post /processes/{processId}/contract-readings': readContract,
};
