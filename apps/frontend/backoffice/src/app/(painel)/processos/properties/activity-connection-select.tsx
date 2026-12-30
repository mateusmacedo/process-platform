import { CFormFeedback, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { ActivityType } from '@/shared/api/activity-type-contract';
import type {
  ConnectionData,
  ConnectionType,
} from '@/shared/api/connection-contract';
import { PanelLink } from '@/shared/ui/panel-link';

import { compatibleConnections } from '../activity-choices';
import { FIELD_LABEL } from '../model/conversion';
import type { ProcessNode } from '../process-graph';
import type { ActivityCommands } from './panel-commands';

/** Onde a pessoa cria a conexão que falta. */
export const CONNECTIONS_HREF = '/administracao/conexoes';

/** O valor dos seletores do bloco de atividade antes da escolha. */
export const NOT_CHOSEN = '';

/** O tipo de conexão no aviso "Nenhuma conexão … neste espaço". */
const CONNECTION_TYPE_NAMES: Readonly<Record<ConnectionType, string>> = {
  http: 'HTTP',
  email: 'de e-mail',
};

interface NoConnectionNoticeProps {
  readonly type: ConnectionType;
}

/** Sem conexão do tipo da atividade no espaço: o caminho até a tela onde ela é criada. */
function NoConnectionNotice({ type }: Readonly<NoConnectionNoticeProps>) {
  return (
    <p className="small mb-3">
      {`Nenhuma conexão ${CONNECTION_TYPE_NAMES[type]} neste espaço. Crie uma em `}
      <PanelLink href={CONNECTIONS_HREF}>Conexões</PanelLink>.
    </p>
  );
}

export interface ConnectionSelectProps {
  readonly node: ProcessNode;
  readonly activity: ActivityType;
  readonly connections: readonly ConnectionData[];
  readonly problem: string | null;
  readonly commands: ActivityCommands;
}

/** A conexão do espaço que a atividade usa, entre as do tipo de conexão dela. */
export function ConnectionSelect({
  node,
  activity,
  connections,
  problem,
  commands,
}: Readonly<ConnectionSelectProps>) {
  const id = useId();
  const feedbackId = useId();
  const current = node.data.connectionId;
  const compatible = compatibleConnections({ connections, activity });
  const chosen = current !== undefined && current !== NOT_CHOSEN;
  if (compatible.length === 0 && !chosen) {
    return <NoConnectionNotice type={activity.connectionType} />;
  }
  const unlisted =
    chosen &&
    !compatible.some((connection) => connection.connectionId === current);
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label={FIELD_LABEL.connectionId}
        invalid={problem !== null}
        aria-describedby={problem === null ? undefined : feedbackId}
        value={current ?? NOT_CHOSEN}
        onChange={(event) =>
          commands.updateBlock({
            nodeId: node.id,
            patch: { connectionId: event.target.value },
          })
        }
      >
        <option value={NOT_CHOSEN} disabled>
          Escolha a conexão
        </option>
        {unlisted ? <option value={current}>{current}</option> : null}
        {compatible.map((connection) => (
          <option key={connection.connectionId} value={connection.connectionId}>
            {connection.name}
          </option>
        ))}
      </CFormSelect>
      {problem === null ? null : (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          {problem}
        </CFormFeedback>
      )}
      {compatible.length === 0 ? (
        <NoConnectionNotice type={activity.connectionType} />
      ) : null}
    </div>
  );
}
