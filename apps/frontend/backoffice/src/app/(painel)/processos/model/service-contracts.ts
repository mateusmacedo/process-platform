/**
 * O contrato importado de um serviço, nos membros `endPoints` e `serviceContracts` do documento: de onde veio, a conexão
 * que o serve e, por operação, onde cada campo vai no transporte. O painel lê e mostra; quem escreve o vínculo é o
 * leitor do arquivo, no serviço `process`.
 */
import type { BaseElement, Declarations } from './declarations';

export type TransportKind = 'http' | 'soap';

export type HttpPlace = 'path' | 'query' | 'header' | 'body';

export const HTTP_PLACES: readonly HttpPlace[] = [
  'path',
  'query',
  'header',
  'body',
];

export interface HttpInputField {
  readonly field: string;
  readonly in: HttpPlace;
  readonly name: string;
}

export interface HttpOutputField {
  readonly field: string;
  readonly name: string;
}

export interface HttpFault {
  readonly errorRef: string;
  readonly status: number;
}

export interface HttpBinding {
  readonly method: string;
  readonly path: string;
  readonly contentType?: string;
  readonly input: readonly HttpInputField[];
  readonly output: readonly HttpOutputField[];
  readonly faults: readonly HttpFault[];
}

export interface SoapElement {
  readonly name: string;
  readonly namespace?: string;
}

export interface SoapPart extends SoapElement {
  /** O campo do processo, com ponto para o de dentro de um objeto. */
  readonly path: string;
}

export interface SoapMessage {
  readonly element: SoapElement;
  readonly parts: readonly SoapPart[];
}

export interface SoapFault {
  readonly errorRef: string;
  readonly element: SoapElement;
}

export interface SoapBinding {
  readonly version: '1.1' | '1.2';
  readonly action?: string;
  readonly input: SoapMessage;
  readonly output?: SoapMessage;
  readonly faults: readonly SoapFault[];
}

interface BindingBase {
  readonly id: string;
  /** A chave da operação no arquivo de origem, só para a reimportação. */
  readonly sourceKey: string;
}

export interface HttpServiceBinding extends BindingBase {
  readonly transport: 'http';
  readonly http: HttpBinding;
}

export interface SoapServiceBinding extends BindingBase {
  readonly transport: 'soap';
  readonly soap: SoapBinding;
}

export type ServiceBinding = HttpServiceBinding | SoapServiceBinding;

export interface ContractSource {
  readonly format: string;
  readonly title?: string;
  readonly version?: string;
}

export interface ServiceContract {
  readonly id: string;
  readonly name: string;
  readonly source: ContractSource;
  readonly endPointRef: string;
  readonly bindings: readonly ServiceBinding[];
}

/** A conexão do workspace que serve um serviço, o `EndPoint` do BPMN. */
export interface EndPointDeclaration extends BaseElement {
  readonly name?: string;
  readonly connectionId?: string;
}

export interface ContractElementParams {
  readonly declarations: Declarations;
  readonly id: string;
}

export function findContract({
  declarations,
  id,
}: ContractElementParams): ServiceContract | undefined {
  return declarations.serviceContracts.find((contract) => contract.id === id);
}

export function findEndPoint({
  declarations,
  id,
}: ContractElementParams): EndPointDeclaration | undefined {
  return declarations.endPoints.find((endPoint) => endPoint.id === id);
}

export interface FoundBinding {
  readonly contract: ServiceContract;
  readonly binding: ServiceBinding;
}

export function findBinding({
  declarations,
  id,
}: ContractElementParams): FoundBinding | undefined {
  for (const contract of declarations.serviceContracts) {
    const binding = contract.bindings.find((candidate) => candidate.id === id);
    if (binding !== undefined) {
      return { contract, binding };
    }
  }
  return undefined;
}

export const TRANSPORT_LABEL: Readonly<Record<TransportKind, string>> = {
  http: 'HTTP',
  soap: 'SOAP',
};

/** A linha que diz como a operação é chamada: o método e o caminho ou a ação do SOAP. */
export function transportLine(binding: ServiceBinding): string {
  if (binding.transport === 'http') {
    return `${binding.http.method} ${binding.http.path}`;
  }
  const { version, action, input } = binding.soap;
  return `SOAP ${version} ${action ?? input.element.name}`;
}

/** Os ids dos pontos de acesso, contratos e vínculos: no documento inteiro, o id não se repete. */
export function contractIds(declarations: Declarations): readonly string[] {
  return [
    ...declarations.endPoints.map(({ id }) => id),
    ...declarations.serviceContracts.flatMap((contract) => [
      contract.id,
      ...contract.bindings.map(({ id }) => id),
    ]),
  ];
}
