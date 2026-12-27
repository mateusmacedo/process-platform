/**
 * As interfaces de serviço declaradas no processo, a `Interface` do BPMN com as operações dela, no formato dos membros
 * `interfaces` e `supportedInterfaceRefs` do documento, com o nome de cada uma e o que cada operação usa.
 */
import type {
  BaseElement,
  Declarations,
  EventDefinitionType,
} from './declarations';

/** Um pedido que o serviço atende: a mensagem que recebe, a que devolve e os erros com que pode responder. */
export interface OperationDeclaration extends BaseElement {
  /** Vazio só no rascunho, como a mensagem de entrada. */
  readonly name: string;
  readonly inMessageRef: string;
  /** Ausente na operação que não responde. */
  readonly outMessageRef?: string;
  readonly errorRefs: readonly string[];
  /** O vínculo do contrato importado; ausente na operação escrita à mão. */
  readonly implementationRef?: string;
}

export interface InterfaceDeclaration extends BaseElement {
  readonly name: string;
  readonly operations: readonly OperationDeclaration[];
  /** O contrato importado que a descreve; ausente na interface escrita à mão. */
  readonly implementationRef?: string;
}

/** O nome da interface ou da operação; sem nome, o id. */
export function serviceName(
  element: InterfaceDeclaration | OperationDeclaration,
): string {
  return element.name.trim() || element.id;
}

export interface FoundOperation {
  readonly owner: InterfaceDeclaration;
  readonly operation: OperationDeclaration;
}

/** Todas as operações declaradas, cada uma com a interface dela, na ordem do documento. */
export function declaredOperations(
  declarations: Declarations,
): readonly FoundOperation[] {
  return declarations.interfaces.flatMap((owner) =>
    owner.operations.map((operation) => ({ owner, operation })),
  );
}

export interface InterfaceElementParams {
  readonly declarations: Declarations;
  readonly id: string;
}

export function findOperation({
  declarations,
  id,
}: InterfaceElementParams): FoundOperation | undefined {
  return declaredOperations(declarations).find(
    ({ operation }) => operation.id === id,
  );
}

/** Como as recusas de remoção e os avisos citam a operação. */
export function operationPlace({ owner, operation }: FoundOperation): string {
  return `operação "${serviceName(operation)}" da interface "${serviceName(owner)}"`;
}

/** Os ids das interfaces e das operações: no documento inteiro, o id não se repete. */
export function interfaceIds(declarations: Declarations): readonly string[] {
  return declarations.interfaces.flatMap((declared) => [
    declared.id,
    ...declared.operations.map(({ id }) => id),
  ]);
}

export interface OperationsUsingParams extends InterfaceElementParams {
  readonly type: EventDefinitionType;
}

/** As operações que recebem ou devolvem a mensagem ou que podem responder com o erro; o resto elas não referem. */
export function operationsUsing({
  declarations,
  type,
  id,
}: OperationsUsingParams): string[] {
  const refsOf = (operation: OperationDeclaration) =>
    type === 'message'
      ? [operation.inMessageRef, operation.outMessageRef]
      : operation.errorRefs;
  return type === 'message' || type === 'error'
    ? declaredOperations(declarations)
        .filter(({ operation }) => refsOf(operation).includes(id))
        .map(operationPlace)
    : [];
}
