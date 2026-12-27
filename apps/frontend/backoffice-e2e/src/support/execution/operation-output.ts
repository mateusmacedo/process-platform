import type { JsonObject } from './records';
import { recordsOf } from './step-graph';

/** A operação escolhida por um bloco, no desenho da versão publicada. */
export interface OperationInDocument {
  readonly document: JsonObject;
  readonly operationRef: string;
}

interface DeclaredList {
  readonly document: JsonObject;
  readonly name: 'interfaces' | 'messages' | 'itemDefinitions';
}

function declared({ document, name }: DeclaredList): readonly JsonObject[] {
  const declarations = (document.declarations ?? {}) as JsonObject;
  return recordsOf(declarations[name]);
}

/** O esquema da resposta da operação, pela mensagem de resposta dela; a operação sem resposta não tem campos. */
export function operationOutputOf({
  document,
  operationRef,
}: OperationInDocument): JsonObject {
  const operation = declared({ document, name: 'interfaces' })
    .flatMap((declaration) => recordsOf(declaration.operations))
    .find(({ id }) => id === operationRef);
  if (operation === undefined) {
    throw new Error(
      `A operação "${operationRef}" não está nas interfaces do desenho: a atividade guiada precisa dela.`,
    );
  }
  const message = declared({ document, name: 'messages' }).find(
    ({ id }) => id === operation.outMessageRef,
  );
  const item = declared({ document, name: 'itemDefinitions' }).find(
    ({ id }) => id === message?.itemRef,
  );
  return (item?.structure ?? {}) as JsonObject;
}
