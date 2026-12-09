import { DraftBar } from './draft-bar';
import type { EditorPublication } from './publication';
import { PublishControls } from './publish-controls';
import type { EditorValidation } from './use-document-validation';
import type { DraftState } from './use-draft';
import { usePublish } from './use-publish';

interface PublishingDraftBarProps {
  readonly validation: EditorValidation;
  readonly draft: DraftState;
  readonly publication: EditorPublication;
  readonly canSave: boolean;
}

function PublishingDraftBar({
  validation,
  draft,
  publication,
  canSave,
}: Readonly<PublishingDraftBarProps>) {
  const publishing = usePublish({ validation, draft, publication });
  return (
    <DraftBar
      status={draft.status}
      everSaved={draft.everSaved}
      canSave={canSave}
      onSave={() => {
        void draft.save();
      }}
    >
      <PublishControls
        canPublish={publication.canPublish}
        blocker={publishing.blocker}
        publishing={publishing.publishing}
        feedback={publishing.feedback}
        versionCount={publication.versionCount}
        onPublish={() => {
          void publishing.publish();
        }}
        onShowVersions={publication.onShowVersions}
      />
    </DraftBar>
  );
}

export interface EditorDraftBarProps {
  readonly validation: EditorValidation;
  readonly draft: DraftState;
  /** Publicação do processo do catálogo; sem ela, a barra só salva o rascunho. */
  readonly publication?: EditorPublication;
  /** A pessoa pode gravar o rascunho; sem isso, a barra só avisa que a tela não grava. */
  readonly canSave: boolean;
}

/** Barra do rascunho do editor: salvar e, no processo do catálogo, publicar e ver as versões. */
export function EditorDraftBar({
  validation,
  draft,
  publication,
  canSave,
}: Readonly<EditorDraftBarProps>) {
  if (publication === undefined) {
    return (
      <DraftBar
        status={draft.status}
        everSaved={draft.everSaved}
        canSave={canSave}
        onSave={() => {
          void draft.save();
        }}
      />
    );
  }
  return (
    <PublishingDraftBar
      validation={validation}
      draft={draft}
      publication={publication}
      canSave={canSave}
    />
  );
}
