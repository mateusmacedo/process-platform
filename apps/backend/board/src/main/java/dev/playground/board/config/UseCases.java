package dev.playground.board.config;

import dev.playground.board.core.application.service.AddBoardLabel;
import dev.playground.board.core.application.service.AddCardBlocker;
import dev.playground.board.core.application.service.AddCardRelation;
import dev.playground.board.core.application.service.AddCardLabel;
import dev.playground.board.core.application.service.AddCardType;
import dev.playground.board.core.application.service.AddChecklistItem;
import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.AddComment;
import dev.playground.board.core.application.service.ArchiveCard;
import dev.playground.board.core.application.service.AssignCard;
import dev.playground.board.core.application.service.AttachFile;
import dev.playground.board.core.application.service.AttachLink;
import dev.playground.board.core.application.service.ChangeCardType;
import dev.playground.board.core.application.service.CheckChecklistItem;
import dev.playground.board.core.application.service.ChooseDoneColumn;
import dev.playground.board.core.application.service.ClearBoardLegacy;
import dev.playground.board.core.application.service.ClearCardDue;
import dev.playground.board.core.application.service.ClearCardLegacy;
import dev.playground.board.core.application.service.ClearCardParent;
import dev.playground.board.core.application.service.ClearCardType;
import dev.playground.board.core.application.service.ClearDoneColumn;
import dev.playground.board.core.application.service.CompleteCardDue;
import dev.playground.board.core.application.service.ConvertChecklistItem;
import dev.playground.board.core.application.service.CopyCard;
import dev.playground.board.core.application.service.CreateBoard;
import dev.playground.board.core.application.service.CreateCard;
import dev.playground.board.core.application.service.DefineCardTypeFields;
import dev.playground.board.core.application.service.DeleteBoard;
import dev.playground.board.core.application.service.DisableBoardRule;
import dev.playground.board.core.application.service.DownloadAttachment;
import dev.playground.board.core.application.service.EditBoard;
import dev.playground.board.core.application.service.EditBoardLabel;
import dev.playground.board.core.application.service.EditCard;
import dev.playground.board.core.application.service.EditCardType;
import dev.playground.board.core.application.service.EditColumn;
import dev.playground.board.core.application.service.EnableBoardRule;
import dev.playground.board.core.application.service.HideColumn;
import dev.playground.board.core.application.service.ListArchivedCards;
import dev.playground.board.core.application.service.ListAttachments;
import dev.playground.board.core.application.service.ListBoards;
import dev.playground.board.core.application.service.ListCardActivity;
import dev.playground.board.core.application.service.ListCardRelations;
import dev.playground.board.core.application.service.ListCards;
import dev.playground.board.core.application.service.ListComments;
import dev.playground.board.core.application.service.LockColumn;
import dev.playground.board.core.application.service.MoveCard;
import dev.playground.board.core.application.service.RemoveAttachment;
import dev.playground.board.core.application.service.RemoveBoardLabel;
import dev.playground.board.core.application.service.RemoveCardBlocker;
import dev.playground.board.core.application.service.RemoveCardRelation;
import dev.playground.board.core.application.service.RemoveCardLabel;
import dev.playground.board.core.application.service.RemoveCardType;
import dev.playground.board.core.application.service.RemoveChecklistItem;
import dev.playground.board.core.application.service.RemoveColumn;
import dev.playground.board.core.application.service.RemoveComment;
import dev.playground.board.core.application.service.RemoveWipLimit;
import dev.playground.board.core.application.service.ReopenCardDue;
import dev.playground.board.core.application.service.RepositionColumn;
import dev.playground.board.core.application.service.RestoreCard;
import dev.playground.board.core.application.service.SetCardDue;
import dev.playground.board.core.application.service.SetCardParent;
import dev.playground.board.core.application.service.SetWipLimit;
import dev.playground.board.core.application.service.ShowColumn;
import dev.playground.board.core.application.service.StoreBoardLegacy;
import dev.playground.board.core.application.service.StoreCardLegacy;
import dev.playground.board.core.application.service.UnassignCard;
import dev.playground.board.core.application.service.UncheckChecklistItem;
import dev.playground.board.core.application.service.UnlockColumn;
import dev.playground.board.core.application.service.ViewBoard;
import dev.playground.board.core.application.service.ViewCard;
import dev.playground.board.core.domain.model.AttachmentId;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.ChecklistItemId;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommentId;
import dev.playground.board.core.domain.model.LabelId;
import dev.playground.board.core.domain.port.out.AttachmentFiles;
import dev.playground.board.core.domain.port.out.Attachments;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CardActivities;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Cards;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Comments;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.board.core.domain.port.out.People;
import dev.playground.board.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;
import java.time.Clock;
import java.util.UUID;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação inteira.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(BoardConfig config) {
    return new TableName(config.tableName());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  ListBoards listBoards(Grants grants, Boards boards) {
    return new ListBoards(grants, boards);
  }

  @Produces
  @ApplicationScoped
  CreateBoard createBoard(Grants grants, Boards boards, Clock clock) {
    return new CreateBoard(grants, boards, () -> new BoardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ViewBoard viewBoard(Grants grants, Boards boards, Columns columns,
      CardTypes cardTypes) {
    return new ViewBoard(grants, boards, columns, cardTypes);
  }

  @Produces
  @ApplicationScoped
  EditBoard editBoard(Grants grants, Boards boards, Clock clock) {
    return new EditBoard(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  ChooseDoneColumn chooseDoneColumn(Grants grants, Boards boards,
      Columns columns, Clock clock) {
    return new ChooseDoneColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ClearDoneColumn clearDoneColumn(Grants grants, Boards boards, Clock clock) {
    return new ClearDoneColumn(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  EnableBoardRule enableBoardRule(Grants grants, Boards boards, Clock clock) {
    return new EnableBoardRule(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  DisableBoardRule disableBoardRule(Grants grants, Boards boards, Clock clock) {
    return new DisableBoardRule(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  DeleteBoard deleteBoard(Grants grants, Boards boards, Clock clock) {
    return new DeleteBoard(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  AddColumn addColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new AddColumn(grants, boards, columns, () -> new ColumnId(newId()),
        clock);
  }

  @Produces
  @ApplicationScoped
  EditColumn editColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new EditColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RepositionColumn repositionColumn(Grants grants, Boards boards,
      Columns columns, Clock clock) {
    return new RepositionColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  SetWipLimit setWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new SetWipLimit(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveWipLimit removeWipLimit(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new RemoveWipLimit(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  LockColumn lockColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new LockColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  UnlockColumn unlockColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new UnlockColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  HideColumn hideColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new HideColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ShowColumn showColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new ShowColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveColumn removeColumn(Grants grants, Boards boards, Columns columns,
      Clock clock) {
    return new RemoveColumn(grants, boards, columns, clock);
  }

  @Produces
  @ApplicationScoped
  ListCards listCards(Grants grants, Boards boards, Cards cards) {
    return new ListCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  CreateCard createCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new CreateCard(grants, boards, columns, cards,
        () -> new CardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ViewCard viewCard(Grants grants, Boards boards, Cards cards) {
    return new ViewCard(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  EditCard editCard(Grants grants, Boards boards, Cards cards,
      CardTypes cardTypes, CardFieldsValidator validator, Clock clock) {
    return new EditCard(grants, boards, cards, cardTypes, validator, clock);
  }

  @Produces
  @ApplicationScoped
  MoveCard moveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    return new MoveCard(grants, boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddCardType addCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    return new AddCardType(grants, boards, cardTypes,
        () -> new CardTypeId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  EditCardType editCardType(Grants grants, Boards boards, CardTypes cardTypes,
      Clock clock) {
    return new EditCardType(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  DefineCardTypeFields defineCardTypeFields(Grants grants, Boards boards,
      CardTypes cardTypes, Clock clock) {
    return new DefineCardTypeFields(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardType removeCardType(Grants grants, Boards boards,
      CardTypes cardTypes, Clock clock) {
    return new RemoveCardType(grants, boards, cardTypes, clock);
  }

  @Produces
  @ApplicationScoped
  ChangeCardType changeCardType(Grants grants, Boards boards, Cards cards,
      CardTypes cardTypes, CardFieldsValidator validator, Clock clock) {
    return new ChangeCardType(grants, boards, cards, cardTypes, validator,
        clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardType clearCardType(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardType(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddBoardLabel addBoardLabel(Grants grants, Boards boards, Clock clock) {
    return new AddBoardLabel(grants, boards, () -> new LabelId(newId()),
        clock);
  }

  @Produces
  @ApplicationScoped
  EditBoardLabel editBoardLabel(Grants grants, Boards boards, Clock clock) {
    return new EditBoardLabel(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveBoardLabel removeBoardLabel(Grants grants, Boards boards,
      Clock clock) {
    return new RemoveBoardLabel(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  AddCardLabel addCardLabel(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardLabel(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardLabel removeCardLabel(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new RemoveCardLabel(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  SetCardDue setCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new SetCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardDue clearCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AssignCard assignCard(Grants grants, People people, Boards boards,
      Cards cards, Clock clock) {
    return new AssignCard(grants, people, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  UnassignCard unassignCard(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new UnassignCard(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  CompleteCardDue completeCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new CompleteCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ReopenCardDue reopenCardDue(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ReopenCardDue(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddChecklistItem addChecklistItem(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddChecklistItem(grants, boards, cards,
        () -> new ChecklistItemId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  CheckChecklistItem checkChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new CheckChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  UncheckChecklistItem uncheckChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new UncheckChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveChecklistItem removeChecklistItem(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveChecklistItem(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ConvertChecklistItem convertChecklistItem(Grants grants, Boards boards,
      Columns columns, Cards cards, Clock clock) {
    return new ConvertChecklistItem(grants, boards, columns, cards,
        () -> new CardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ArchiveCard archiveCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new ArchiveCard(grants, boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RestoreCard restoreCard(Grants grants, Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new RestoreCard(grants, boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  CopyCard copyCard(Grants grants, Boards boards, Columns columns, Cards cards,
      Clock clock) {
    return new CopyCard(grants, boards, columns, cards,
        () -> new CardId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  ListArchivedCards listArchivedCards(Grants grants, Boards boards,
      Cards cards) {
    return new ListArchivedCards(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  SetCardParent setCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new SetCardParent(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardParent clearCardParent(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardParent(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  AddCardBlocker addCardBlocker(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardBlocker(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardBlocker removeCardBlocker(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveCardBlocker(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ListCardRelations listCardRelations(Grants grants, Boards boards,
      Cards cards) {
    return new ListCardRelations(grants, boards, cards);
  }

  @Produces
  @ApplicationScoped
  AddCardRelation addCardRelation(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new AddCardRelation(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  RemoveCardRelation removeCardRelation(Grants grants, Boards boards,
      Cards cards, Clock clock) {
    return new RemoveCardRelation(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ListComments listComments(Grants grants, Cards cards, Comments comments) {
    return new ListComments(grants, cards, comments);
  }

  @Produces
  @ApplicationScoped
  ListCardActivity listCardActivity(Grants grants, Cards cards,
      CardActivities activities) {
    return new ListCardActivity(grants, cards, activities);
  }

  @Produces
  @ApplicationScoped
  StoreCardLegacy storeCardLegacy(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new StoreCardLegacy(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearCardLegacy clearCardLegacy(Grants grants, Boards boards, Cards cards,
      Clock clock) {
    return new ClearCardLegacy(grants, boards, cards, clock);
  }

  @Produces
  @ApplicationScoped
  StoreBoardLegacy storeBoardLegacy(Grants grants, Boards boards,
      Clock clock) {
    return new StoreBoardLegacy(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  ClearBoardLegacy clearBoardLegacy(Grants grants, Boards boards,
      Clock clock) {
    return new ClearBoardLegacy(grants, boards, clock);
  }

  @Produces
  @ApplicationScoped
  AddComment addComment(Grants grants, Cards cards, Comments comments,
      Clock clock) {
    return new AddComment(grants, cards, comments,
        () -> new CommentId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  RemoveComment removeComment(Grants grants, Cards cards, Comments comments,
      Clock clock) {
    return new RemoveComment(grants, cards, comments, clock);
  }

  @Produces
  @ApplicationScoped
  ListAttachments listAttachments(Grants grants, Cards cards,
      Attachments attachments) {
    return new ListAttachments(grants, cards, attachments);
  }

  @Produces
  @ApplicationScoped
  AttachFile attachFile(Grants grants, Cards cards, Attachments attachments,
      AttachmentFiles files, Clock clock) {
    return new AttachFile(grants, cards, attachments, files,
        () -> new AttachmentId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  AttachLink attachLink(Grants grants, Cards cards, Attachments attachments,
      Clock clock) {
    return new AttachLink(grants, cards, attachments,
        () -> new AttachmentId(newId()), clock);
  }

  @Produces
  @ApplicationScoped
  RemoveAttachment removeAttachment(Grants grants, Cards cards,
      Attachments attachments, AttachmentFiles files, Clock clock) {
    return new RemoveAttachment(grants, cards, attachments, files, clock);
  }

  @Produces
  @ApplicationScoped
  DownloadAttachment downloadAttachment(Grants grants, Cards cards,
      Attachments attachments, AttachmentFiles files) {
    return new DownloadAttachment(grants, cards, attachments, files);
  }

  private static String newId() {
    return UUID.randomUUID().toString();
  }
}
