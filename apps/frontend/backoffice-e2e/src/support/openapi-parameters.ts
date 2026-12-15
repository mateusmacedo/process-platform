/** Um parâmetro da operação no OpenAPI: onde ele vai, o nome, se é obrigatório e o schema do valor. */
export interface OperationParameter {
  readonly name: string;
  readonly in: string;
  readonly required?: boolean;
  readonly schema?: unknown;
}

/** Os cabeçalhos (com o nome em minúsculas, como o Playwright os entrega) e a consulta do pedido. */
export interface ParameterSources {
  readonly headers: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
}

export interface ParameterRead {
  readonly parameter: OperationParameter;
  readonly sources: ParameterSources;
}

function isArraySchema(schema: unknown): boolean {
  if (typeof schema !== 'object' || schema === null) {
    return false;
  }
  return (schema as { readonly type?: unknown }).type === 'array';
}

/**
 * O valor de um parâmetro de cabeçalho ou de consulta como o schema dele o lê: a lista de todos os valores repetidos
 * quando o schema é `array` (o `style: form` com `explode`), o texto nos outros. `undefined` quando o pedido não o traz
 * ou quando ele vai em outro lugar (o do caminho já casou com a rota).
 */
export function parameterValue({ parameter, sources }: ParameterRead): unknown {
  if (parameter.in === 'header') {
    return sources.headers[parameter.name.toLowerCase()];
  }
  if (parameter.in !== 'query') {
    return undefined;
  }
  if (isArraySchema(parameter.schema)) {
    const values = sources.query.getAll(parameter.name);
    return values.length === 0 ? undefined : values;
  }
  return sources.query.get(parameter.name) ?? undefined;
}
