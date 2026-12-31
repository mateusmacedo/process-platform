import { CButton, CFormTextarea } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { BoardCommands } from '../board-commands';
import type { BoardCard } from '../model/board';
import type { CardComment } from '../model/card-extras';
import { MAX_COMMENT_LENGTH } from '../model/comments';
import { ReadMore } from '../read-more';
import { useCardComments } from './use-card-readings';

const moment = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

export interface CommentsSectionProps {
  readonly card: BoardCard;
  readonly commands: Pick<BoardCommands, 'addComment' | 'removeComment'>;
}

interface CommentItemProps {
  readonly comment: CardComment;
  /** Só quem escreveu vê "Excluir". */
  readonly removable: boolean;
  readonly onRemove: () => void;
}

function CommentItem({
  comment,
  removable,
  onRemove,
}: Readonly<CommentItemProps>) {
  return (
    <li className="border rounded p-2">
      <div className="d-flex align-items-baseline gap-2">
        <strong className="small">{comment.author}</strong>
        <span className="small text-body-secondary">
          {moment.format(new Date(comment.at))}
        </span>
        {removable ? (
          <CButton
            type="button"
            color="danger"
            variant="ghost"
            size="sm"
            className="ms-auto py-0"
            aria-label={`Excluir o comentário de ${comment.author}`}
            onClick={onRemove}
          >
            Excluir
          </CButton>
        ) : null}
      </div>
      <p className="mb-0 kanban-comment__text">{comment.text}</p>
    </li>
  );
}

/**
 * Comentários do card, do mais antigo para o mais recente, e o campo para comentar. No quadro do serviço, os
 * comentários chegam aos poucos, com o nome de quem escreveu, e só quem escreveu vê "Excluir".
 *
 * NOTE: Ctrl+Enter envia, como nos campos de comentário mais comuns; Enter sozinho quebra a linha.
 */
export function CommentsSection({
  card,
  commands,
}: Readonly<CommentsSectionProps>) {
  const headingId = useId();
  const inputId = useId();
  const [draft, setDraft] = useState('');
  useFormGuard({ value: draft, pristine: '' });
  const { comments, canRemove, pages } = useCardComments(card);
  const more = pages?.hasMore === true ? '+' : '';

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (draft.trim()) {
      commands.addComment({ cardId: card.id, text: draft });
      setDraft('');
    }
  }

  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="h6">
        Comentários ({comments.length}
        {more})
      </h3>
      {comments.length > 0 ? (
        <ul className="list-unstyled d-grid gap-2 mb-2">
          {comments.map((comment) => (
            <CommentItem
              key={comment.id}
              comment={comment}
              removable={canRemove(comment)}
              onRemove={() =>
                commands.removeComment({
                  cardId: card.id,
                  commentId: comment.id,
                  revision: comment.revision,
                })
              }
            />
          ))}
        </ul>
      ) : null}
      {pages ? (
        <ReadMore
          pages={pages}
          loadingLabel="Carregando os comentários…"
          moreLabel="Carregar mais comentários"
          retryLabel="Ler os comentários de novo"
        />
      ) : null}
      <form onSubmit={submit} className="d-grid gap-2">
        <CFormTextarea
          id={inputId}
          aria-label="Novo comentário"
          placeholder="Escreva um comentário"
          rows={2}
          maxLength={MAX_COMMENT_LENGTH}
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && (event.ctrlKey || event.metaKey)) {
              event.currentTarget.form?.requestSubmit();
            }
          }}
        />
        <div>
          <CButton
            type="submit"
            color="primary"
            size="sm"
            disabled={!draft.trim()}
          >
            Comentar
          </CButton>
        </div>
      </form>
    </section>
  );
}
