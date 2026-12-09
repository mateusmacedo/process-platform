const LOCAL_REF_PREFIX = '#/';

/** A cópia do schema com as referências locais apontando para o contrato inteiro, registrado no Ajv com este id. */
export function contractRefsOf(
  contractId: string,
): (schema: unknown) => unknown {
  function withContractRefs(schema: unknown): unknown {
    if (Array.isArray(schema)) {
      return schema.map(withContractRefs);
    }
    if (typeof schema !== 'object' || schema === null) {
      return schema;
    }
    const copy: Record<string, unknown> = {};
    for (const [key, value] of Object.entries(schema)) {
      const isLocalRef =
        key === '$ref' &&
        typeof value === 'string' &&
        value.startsWith(LOCAL_REF_PREFIX);
      copy[key] = isLocalRef
        ? `${contractId}${value}`
        : withContractRefs(value);
    }
    return copy;
  }
  return withContractRefs;
}
