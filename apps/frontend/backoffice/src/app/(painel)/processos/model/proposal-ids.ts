/** Troca os ids de uma proposta de contrato, e todas as referências a eles, pelos do processo. */
import type { Declarations } from './declarations';
import type { OperationDeclaration } from './interfaces';
import type {
  ServiceBinding,
  ServiceContract,
  SoapFault,
} from './service-contracts';

/** Os ids de tudo o que uma proposta declara, na ordem em que o documento os lista. */
export function proposalIds(proposal: Declarations): readonly string[] {
  return [
    ...proposal.itemDefinitions,
    ...proposal.messages,
    ...proposal.errors,
    ...proposal.interfaces.flatMap((declared) => [
      declared,
      ...declared.operations,
    ]),
    ...proposal.endPoints,
    ...proposal.serviceContracts.flatMap((contract) => [
      contract,
      ...contract.bindings,
    ]),
  ].map(({ id }) => id);
}

type Rename = (ref: string) => string;

interface RenamedOperationParams {
  readonly operation: OperationDeclaration;
  readonly rename: Rename;
}

function renamedOperation({
  operation,
  rename,
}: RenamedOperationParams): OperationDeclaration {
  const { outMessageRef, implementationRef } = operation;
  return {
    ...operation,
    id: rename(operation.id),
    inMessageRef: rename(operation.inMessageRef),
    errorRefs: operation.errorRefs.map(rename),
    ...(outMessageRef && { outMessageRef: rename(outMessageRef) }),
    ...(implementationRef && {
      implementationRef: rename(implementationRef),
    }),
  };
}

interface RenamedBindingParams {
  readonly binding: ServiceBinding;
  readonly rename: Rename;
}

function renamedBinding({
  binding,
  rename,
}: RenamedBindingParams): ServiceBinding {
  const id = rename(binding.id);
  if (binding.transport === 'http') {
    const faults = binding.http.faults.map((fault) => ({
      ...fault,
      errorRef: rename(fault.errorRef),
    }));
    return { ...binding, id, http: { ...binding.http, faults } };
  }
  const faults: readonly SoapFault[] = binding.soap.faults.map((fault) => ({
    ...fault,
    errorRef: rename(fault.errorRef),
  }));
  return { ...binding, id, soap: { ...binding.soap, faults } };
}

interface RenamedContractParams {
  readonly contract: ServiceContract;
  readonly rename: Rename;
}

function renamedContract({
  contract,
  rename,
}: RenamedContractParams): ServiceContract {
  return {
    ...contract,
    id: rename(contract.id),
    endPointRef: rename(contract.endPointRef),
    bindings: contract.bindings.map((binding) =>
      renamedBinding({ binding, rename }),
    ),
  };
}

export interface RenameProposalParams {
  readonly proposal: Declarations;
  /** O id novo de cada id da proposta; o que ficar de fora continua como está. */
  readonly ids: ReadonlyMap<string, string>;
}

export function renameProposal({
  proposal,
  ids,
}: RenameProposalParams): Declarations {
  const rename: Rename = (ref) => ids.get(ref) ?? ref;
  return {
    ...proposal,
    itemDefinitions: proposal.itemDefinitions.map((item) => ({
      ...item,
      id: rename(item.id),
    })),
    messages: proposal.messages.map((message) => ({
      ...message,
      id: rename(message.id),
      ...(message.itemRef && { itemRef: rename(message.itemRef) }),
    })),
    errors: proposal.errors.map((error) => ({
      ...error,
      id: rename(error.id),
      ...(error.structureRef && { structureRef: rename(error.structureRef) }),
    })),
    interfaces: proposal.interfaces.map((declared) => ({
      ...declared,
      id: rename(declared.id),
      ...(declared.implementationRef && {
        implementationRef: rename(declared.implementationRef),
      }),
      operations: declared.operations.map((operation) =>
        renamedOperation({ operation, rename }),
      ),
    })),
    endPoints: proposal.endPoints.map((endPoint) => ({
      ...endPoint,
      id: rename(endPoint.id),
    })),
    serviceContracts: proposal.serviceContracts.map((contract) =>
      renamedContract({ contract, rename }),
    ),
  };
}
