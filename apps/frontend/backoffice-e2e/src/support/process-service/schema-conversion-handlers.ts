import type { ServiceAnswer } from '../service-types';
import {
  bodyOf,
  type ProcessHandlers,
  type ProcessRequest,
  refuseInput,
} from './request';
import { PURCHASE_CONVERSION } from './schema-conversion-sample';

const OK = 200;

function expectJson(text: string): void {
  try {
    JSON.parse(text);
  } catch {
    refuseInput('O arquivo não é um JSON válido.');
  }
}

/**
 * A resposta do pedido de compra para qualquer arquivo que seja JSON.
 *
 * NOTE: as regras da conversão são do serviço, que tem os testes delas; aqui importa o que a tela faz com a resposta.
 */
function convertSchema(request: ProcessRequest): ServiceAnswer {
  const { schema } = bodyOf(request);
  expectJson(String(schema));
  return { status: OK, body: PURCHASE_CONVERSION };
}

export const SCHEMA_CONVERSION_HANDLERS: ProcessHandlers = {
  'post /schema-conversions': convertSchema,
};
