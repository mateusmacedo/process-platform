/** Uma pessoa num workspace. */
export interface Participation {
  readonly personId: string;
  readonly workspaceId: string;
}

function participationKey({ personId, workspaceId }: Participation): string {
  return `${personId} ${workspaceId}`;
}

/**
 * Quem participa de cada workspace, como os serviços conferem no `access` a cada pedido (porta `Grants`, ADR 0033). Por
 * padrão, a pessoa logada participa de todo workspace que pede, e nada muda para quem não usa isto. `revoke` tira a
 * pessoa de um workspace: os quatro serviços simulados passam a recusar com `403 forbidden` o que ela pedir nele, mesmo
 * com a sessão do BFF ainda listando o workspace, como acontece com quem foi removido depois de entrar.
 */
export class WorkspaceGrants {
  private readonly revoked = new Set<string>();
  private readonly signedInPerson: () => string | null;

  /** `signedInPerson` diz quem está logado agora, ou `null` sem sessão. */
  constructor(signedInPerson: () => string | null) {
    this.signedInPerson = signedInPerson;
  }

  /** A pessoa deixa de participar do workspace. */
  revoke(participation: Participation): void {
    this.revoked.add(participationKey(participation));
  }

  /** A pessoa logada participa do workspace; sem sessão, a recusa é do BFF, e não daqui. */
  admits(workspaceId: string): boolean {
    const personId = this.signedInPerson();
    if (personId === null) {
      return true;
    }
    return !this.revoked.has(participationKey({ personId, workspaceId }));
  }
}
