import { useState } from 'react';

import type { PartnerApi } from '@/shared/api/partner-api';
import { defaultPartnerApi } from '@/shared/api/partner-api-default';
import { EmptyState } from '@/shared/ui/states';

import {
  type Collaboration,
  isEmptyCollaboration,
} from '../model/collaboration';
import { addParticipant } from '../model/collaboration-edits';
import { addMessageFlow } from '../model/message-flow-edits';
import type { CollaborationChange } from './collaboration-change';
import { CollaborationDetails } from './collaboration-details';
import type {
  DefinitionsEditor,
  DefinitionsTabProps,
} from './definitions-types';
import { MessageFlowsSection } from './message-flows-section';
import { ParticipantsSection } from './participants-section';
import { PartnersNotice } from './partners-notice';
import { useCollaborationChoices } from './use-collaboration-choices';
import { useFlowElements } from './use-flow-elements';

const UNKNOWN_PROCESS_NAME = 'Este processo';
const EMPTY_MESSAGE =
  'Este processo não conversa com ninguém. Declare os participantes, como um fornecedor ou outro processo, e as mensagens trocadas com cada um.';
const NO_COLLABORATION: Collaboration = {
  id: '',
  participants: [],
  messageFlows: [],
};

/** O aviso do que mudou junto, com a colaboração de antes: desfazer a mudança volta a ela, e o aviso perde o sentido. */
interface ChangeNotice {
  readonly text: string;
  readonly before: Collaboration | undefined;
}

interface CollaborationCommandsParams {
  readonly collaboration: Collaboration | undefined;
  readonly editor: DefinitionsEditor;
  readonly processName: string;
}

/** As mudanças da colaboração no rascunho e o aviso do que mudou junto, que some na mudança seguinte. */
function useCollaborationCommands({
  collaboration,
  editor,
  processName,
}: CollaborationCommandsParams) {
  const [notice, setNotice] = useState<ChangeNotice | null>(null);
  const outdated = notice === null || notice.before === collaboration;

  function change({ update, key }: CollaborationChange) {
    setNotice(null);
    editor.changeDeclarations({
      key: key === undefined ? undefined : `collaboration:${key}`,
      update: (current) =>
        current.collaboration === undefined
          ? current
          : { ...current, collaboration: update(current.collaboration) },
    });
  }

  function createParticipant() {
    setNotice(null);
    editor.changeDeclarations({
      update: (current) => ({
        ...current,
        collaboration: addParticipant({
          collaboration: current.collaboration,
          processName,
          createId: editor.createId,
        }),
      }),
    });
  }

  function createMessageFlow() {
    change({
      update: (current) =>
        addMessageFlow({ collaboration: current, id: editor.createId() }),
    });
  }

  return {
    notice: outdated ? '' : notice.text,
    notify: (text: string) => setNotice({ text, before: collaboration }),
    change,
    createParticipant,
    createMessageFlow,
  };
}

export interface CollaborationTabProps extends DefinitionsTabProps {
  /** O nome do processo aberto, que o participante dele recebe ao nascer. */
  readonly processName?: string;
  /** O cadastro de parceiros; por padrão, o do painel. */
  readonly partnerApi?: PartnerApi;
}

/**
 * A aba da colaboração: os participantes com quem o processo conversa e os fluxos de mensagem entre eles.
 *
 * NOTE: a seção dos participantes é a mesma com a aba vazia, para o botão que cria o primeiro não perder o foco.
 */
export function CollaborationTab({
  declarations,
  graph,
  issues,
  editor,
  readOnly,
  processName = UNKNOWN_PROCESS_NAME,
  partnerApi = defaultPartnerApi,
}: Readonly<CollaborationTabProps>) {
  const { collaboration } = declarations;
  const { partners, nodeTypes } = useCollaborationChoices(partnerApi);
  const flowElements = useFlowElements({ graph, collaboration, nodeTypes });
  const commands = useCollaborationCommands({
    collaboration,
    editor,
    processName,
  });
  const empty = isEmptyCollaboration(collaboration);
  const part = {
    collaboration: collaboration ?? NO_COLLABORATION,
    issues,
    readOnly,
    onChange: commands.change,
  };
  return (
    <>
      <output className="d-block small text-body-secondary">
        {commands.notice}
      </output>
      {empty ? <EmptyState message={EMPTY_MESSAGE} /> : null}
      {empty ? null : (
        <>
          <p className="small text-body-secondary">
            O desenho dos participantes e dos fluxos no canvas vem numa próxima
            etapa: por enquanto, eles aparecem só nesta aba.
          </p>
          <PartnersNotice partners={partners} />
          <CollaborationDetails {...part} />
        </>
      )}
      {empty && readOnly ? null : (
        <ParticipantsSection
          {...part}
          partners={
            partners.phase.kind === 'ready' ? partners.items : undefined
          }
          onAdd={commands.createParticipant}
          onNotice={commands.notify}
        />
      )}
      {empty ? null : (
        <MessageFlowsSection
          {...part}
          flowElements={flowElements}
          onAdd={commands.createMessageFlow}
        />
      )}
    </>
  );
}
