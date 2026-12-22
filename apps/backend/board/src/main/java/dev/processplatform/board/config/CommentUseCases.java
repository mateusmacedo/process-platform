package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.AddComment;
import dev.processplatform.board.core.application.service.ListComments;
import dev.processplatform.board.core.application.service.RemoveComment;
import dev.processplatform.board.core.domain.model.CommentId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Comments;
import dev.processplatform.board.core.domain.port.out.Grants;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso dos comentários do cartão. */
@ApplicationScoped
public class CommentUseCases {

  @Produces
  @ApplicationScoped
  ListComments listComments(Grants grants, Cards cards, Comments comments) {
    return new ListComments(grants, cards, comments);
  }

  @Produces
  @ApplicationScoped
  AddComment addComment(Grants grants, Cards cards, Comments comments,
      Clock clock) {
    return new AddComment(grants, cards, comments,
        () -> new CommentId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  RemoveComment removeComment(Grants grants, Cards cards, Comments comments,
      Clock clock) {
    return new RemoveComment(grants, cards, comments, clock);
  }
}
