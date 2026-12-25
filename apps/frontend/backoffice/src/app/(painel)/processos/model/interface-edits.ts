/** Edição das interfaces de serviço do processo e das operações delas, sempre devolvendo uma cópia. */
import { numberedName, type RemoveParams } from './declaration-edits';
import type { Declarations } from './declarations';
import type { InterfaceDeclaration, OperationDeclaration } from './interfaces';

const BASE_INTERFACE_NAME = 'servico';
const BASE_OPERATION_NAME = 'operacao';

interface Named {
  readonly name: string;
}

interface FreeNameParams {
  readonly base: string;
  readonly existing: readonly Named[];
}

function freeName({ base, existing }: FreeNameParams): string {
  const taken = new Set(existing.map(({ name }) => name));
  return numberedName({ base, taken });
}

export interface NewInterfaceParams {
  readonly declarations: Declarations;
  readonly id: string;
}

/** Uma interface nova, com um nome que nenhuma outra usa e ainda sem operações. */
export function addInterface({
  declarations,
  id,
}: NewInterfaceParams): Declarations {
  const existing = declarations.interfaces;
  const name = freeName({ base: BASE_INTERFACE_NAME, existing });
  return {
    ...declarations,
    interfaces: [...existing, { id, name, operations: [] }],
  };
}

export interface ChangeInterfaceParams extends NewInterfaceParams {
  readonly change: (declared: InterfaceDeclaration) => InterfaceDeclaration;
}

export function changeInterface({
  declarations,
  id,
  change,
}: ChangeInterfaceParams): Declarations {
  return {
    ...declarations,
    interfaces: declarations.interfaces.map((declared) =>
      declared.id === id ? change(declared) : declared,
    ),
  };
}

export interface OfferParams {
  readonly declarations: Declarations;
  readonly id: string;
  readonly offered: boolean;
}

/** O processo passa a oferecer a interface, uma vez só e no fim, ou deixa de oferecê-la. */
export function withOfferedInterface({
  declarations,
  id,
  offered,
}: OfferParams): Declarations {
  const others = declarations.supportedInterfaceRefs.filter(
    (ref) => ref !== id,
  );
  return {
    ...declarations,
    supportedInterfaceRefs: offered ? [...others, id] : others,
  };
}

/** Tira a interface com as operações dela, e o processo deixa de oferecê-la. */
export function removeInterface({
  declarations,
  id,
}: RemoveParams): Declarations {
  return withOfferedInterface({
    declarations: {
      ...declarations,
      interfaces: declarations.interfaces.filter(
        (declared) => declared.id !== id,
      ),
    },
    id,
    offered: false,
  });
}

export interface NewOperationParams extends NewInterfaceParams {
  readonly interfaceId: string;
}

/** Uma operação nova no fim da interface, com um nome livre nela e a mensagem de entrada por escolher. */
export function addOperation({
  declarations,
  interfaceId,
  id,
}: NewOperationParams): Declarations {
  return changeInterface({
    declarations,
    id: interfaceId,
    change: (declared) => {
      const existing = declared.operations;
      const name = freeName({ base: BASE_OPERATION_NAME, existing });
      const operation = { id, name, inMessageRef: '', errorRefs: [] };
      return { ...declared, operations: [...existing, operation] };
    },
  });
}

export interface ChangeOperationParams extends NewOperationParams {
  readonly change: (operation: OperationDeclaration) => OperationDeclaration;
}

export function changeOperation({
  declarations,
  interfaceId,
  id,
  change,
}: ChangeOperationParams): Declarations {
  return changeInterface({
    declarations,
    id: interfaceId,
    change: (declared) => ({
      ...declared,
      operations: declared.operations.map((operation) =>
        operation.id === id ? change(operation) : operation,
      ),
    }),
  });
}

export function removeOperation({
  declarations,
  interfaceId,
  id,
}: NewOperationParams): Declarations {
  return changeInterface({
    declarations,
    id: interfaceId,
    change: (declared) => ({
      ...declared,
      operations: declared.operations.filter(
        (operation) => operation.id !== id,
      ),
    }),
  });
}

export interface OperationErrorParams {
  readonly operation: OperationDeclaration;
  readonly errorId: string;
  readonly included: boolean;
}

/** A operação com o erro, uma vez só e no fim, ou sem ele. */
export function withOperationError({
  operation,
  errorId,
  included,
}: OperationErrorParams): OperationDeclaration {
  const others = operation.errorRefs.filter((ref) => ref !== errorId);
  return { ...operation, errorRefs: included ? [...others, errorId] : others };
}
