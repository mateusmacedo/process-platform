import { describe, expect, it } from 'vitest';
import {
  BOARD_REQUIRED_TEXT,
  COLUMN_REQUIRED_TEXT,
  type InboundDraft,
  inboundCreationFields,
  inboundProblems,
  NAME_REQUIRED_TEXT,
} from './inbound-draft';

const CARD_DRAFT: InboundDraft = {
  name: '  Pedidos do site  ',
  kind: 'CREATE_CARD',
  boardId: 'board-1',
  columnId: 'col-1',
  enabled: true,
};

describe('inboundProblems', () => {
  it('aponta o nome vazio', () => {
    expect(inboundProblems({ ...CARD_DRAFT, name: '  ' })).toEqual({
      name: NAME_REQUIRED_TEXT,
    });
  });

  it('exige quadro e coluna quando cria cartão', () => {
    expect(
      inboundProblems({ ...CARD_DRAFT, boardId: '', columnId: '' }),
    ).toEqual({
      boardId: BOARD_REQUIRED_TEXT,
      columnId: COLUMN_REQUIRED_TEXT,
    });
  });

  it('não pede alvo quando sinaliza execução', () => {
    expect(
      inboundProblems({
        ...CARD_DRAFT,
        kind: 'SIGNAL_RUN',
        boardId: '',
        columnId: '',
      }),
    ).toEqual({});
  });
});

describe('inboundCreationFields', () => {
  it('apara o nome e leva o alvo quando cria cartão', () => {
    expect(inboundCreationFields(CARD_DRAFT)).toEqual({
      name: 'Pedidos do site',
      kind: 'CREATE_CARD',
      target: { boardId: 'board-1', columnId: 'col-1' },
      enabled: true,
    });
  });

  it('não leva alvo quando sinaliza execução', () => {
    expect(
      inboundCreationFields({ ...CARD_DRAFT, kind: 'SIGNAL_RUN' }),
    ).toEqual({
      name: 'Pedidos do site',
      kind: 'SIGNAL_RUN',
      target: null,
      enabled: true,
    });
  });
});

describe('inboundCreationFields: publicar sinal e mensagem', () => {
  it.each(['PUBLISH_SIGNAL', 'PUBLISH_MESSAGE'] as const)(
    '%s não leva alvo nem exige quadro e coluna',
    (kind) => {
      const draft = {
        ...CARD_DRAFT,
        name: ' Pagamentos ',
        boardId: '',
        columnId: '',
        kind,
      };

      expect(inboundProblems(draft)).toEqual({});
      expect(inboundCreationFields(draft)).toEqual({
        name: 'Pagamentos',
        kind,
        target: null,
        enabled: true,
      });
    },
  );
});
