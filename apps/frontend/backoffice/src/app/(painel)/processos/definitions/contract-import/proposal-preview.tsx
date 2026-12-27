'use client';

import type {
  ListedOperation,
  ReadNotice,
} from '@/shared/api/contract-reading-contract';

import type { Declarations } from '../../model/declarations';
import { fieldsOfMessage } from '../../model/operation-activity';
import { findBinding, transportLine } from '../../model/service-contracts';
import { leafPaths } from '../../model/structure-paths';

const WHOLE_FILE = 'Arquivo';

interface NoticeGroup {
  readonly title: string;
  readonly notices: readonly ReadNotice[];
}

interface GroupingParams {
  readonly notices: readonly ReadNotice[];
  readonly operations: readonly ListedOperation[];
}

/** Os avisos pela operação em que o caminho deles começa; o que não é de nenhuma fica no arquivo. */
export function groupNotices({
  notices,
  operations,
}: GroupingParams): readonly NoticeGroup[] {
  const byLength = operations.toSorted(
    (a, b) => b.sourceKey.length - a.sourceKey.length,
  );
  const groups = new Map<string, ReadNotice[]>();
  for (const notice of notices) {
    const owner = byLength.find(({ sourceKey }) =>
      notice.path.startsWith(sourceKey),
    );
    const title = owner?.name ?? WHOLE_FILE;
    groups.set(title, [...(groups.get(title) ?? []), notice]);
  }
  return [...groups].map(([title, grouped]) => ({ title, notices: grouped }));
}

interface MessageFieldsProps {
  readonly proposal: Declarations;
  readonly messageRef: string;
}

function MessageFields({ proposal, messageRef }: Readonly<MessageFieldsProps>) {
  const message = proposal.messages.find(({ id }) => id === messageRef);
  const fields = leafPaths(
    fieldsOfMessage({ declarations: proposal, messageRef }),
  );
  return (
    <>
      <span className="d-block">{`Mensagem: ${message?.name}`}</span>
      <ul>
        {fields.map(({ path, label }) => (
          <li key={path}>{label}</li>
        ))}
      </ul>
    </>
  );
}

export interface ProposalPreviewProps {
  readonly proposal: Declarations;
  readonly groups: readonly NoticeGroup[];
}

/** O que entra no processo: a interface, as operações, as mensagens com os campos, os erros e os avisos. */
export function ProposalPreview({
  proposal,
  groups,
}: Readonly<ProposalPreviewProps>) {
  return (
    <section aria-label="Prévia do contrato" className="small">
      {proposal.interfaces.map((declared) => (
        <div key={declared.id}>
          <p className="fw-semibold mb-1">{`Interface: ${declared.name}`}</p>
          <ul>
            {declared.operations.map((operation) => {
              const found = findBinding({
                declarations: proposal,
                id: operation.implementationRef ?? '',
              });
              const refs = [
                operation.inMessageRef,
                operation.outMessageRef,
              ].filter((ref): ref is string => ref !== undefined);
              return (
                <li key={operation.id}>
                  <span className="d-block fw-semibold">{operation.name}</span>
                  {found ? (
                    <span className="d-block">
                      {transportLine(found.binding)}
                    </span>
                  ) : null}
                  {refs.map((ref) => (
                    <MessageFields
                      key={ref}
                      proposal={proposal}
                      messageRef={ref}
                    />
                  ))}
                </li>
              );
            })}
          </ul>
        </div>
      ))}
      {proposal.interfaces.length === 0
        ? proposal.messages.map(({ id }) => (
            <MessageFields key={id} proposal={proposal} messageRef={id} />
          ))
        : null}
      {proposal.errors.length > 0 ? (
        <>
          <p className="fw-semibold mb-1">Erros</p>
          <ul>
            {proposal.errors.map((error) => (
              <li key={error.id}>{`${error.name} (${error.errorCode})`}</li>
            ))}
          </ul>
        </>
      ) : null}
      {groups.map((group) => (
        <div key={group.title}>
          <p className="fw-semibold mb-1">{`Avisos: ${group.title}`}</p>
          <ul>
            {group.notices.map((notice) => (
              <li key={`${notice.code}:${notice.path}`}>{notice.message}</li>
            ))}
          </ul>
        </div>
      ))}
    </section>
  );
}
