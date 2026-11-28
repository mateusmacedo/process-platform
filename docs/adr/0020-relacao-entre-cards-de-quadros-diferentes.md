# ADR 0020: Relação entre cards de quadros diferentes

- **Status**: Aceito
- **Data**: 2026-11-28

## Contexto

Os quadros do painel são independentes: cada um é um documento inteiro na API (`PUT /boards/{id}`, com revisão), ou uma chave no `localStorage`. As ligações que existiam (bloqueio, card pai, etapa entregue a um card filho) valem só dentro do mesmo quadro.

O trabalho real cruza quadros. A compra de um notebook existe por causa de uma admissão; uma reclamação de entrega motiva a renegociação do frete e a contratação de um conferente. Sem uma ligação, quem abre um card não chega ao outro e não sabe que ele existe.

A API grava um documento por chamada. Não há gravação de dois quadros numa operação só, e cada quadro pode estar aberto por outra pessoa.

## Decisão

**A relação fica gravada nos dois cards.** `BoardCard.relations` é uma lista opcional de `{ boardId, boardName, cardId, key, title }`. O código, o título e o nome do quadro são cópias do momento da relação, para o card mostrar a outra ponta sem ler o outro quadro.

**A ponta do outro quadro é gravada primeiro.** A tela lê o quadro de destino, aplica a relação e grava com a revisão lida. Só se der certo grava a ponta do quadro aberto. A falha na outra ponta não muda nada no quadro aberto, e a tela mostra o motivo.

**A gravação no outro quadro pode ser repetida.** Acrescentar uma relação que já existe, ou tirar uma que já saiu, não muda nada. Por isso a revisão recusada (412) leva a ler de novo e reaplicar, até três vezes.

**O desfazer recomeça depois de uma relação.** Desfazer só a ponta do quadro aberto deixaria a outra sozinha.

**A porta é `RelatedBoards`** (`quadro/store/related-boards.ts`), com um adaptador para a API e outro para o navegador, como os demais dados do painel.

Alternativa que ficou de fora:

- **Gravar só no card de origem e montar o "citado em" lendo os outros quadros**: uma gravação por relação e nenhuma ponta sozinha, mas a outra ponta só aparece depois de ler todos os quadros. Era a recomendação técnica; a escolha do usuário foi ver a relação nos dois cards sem leitura extra.

## Consequências

- **Ganhos**: cada card mostra as relações dele na hora, com link para o card do outro quadro (`/quadro?quadro=<id>&card=<código>`) e um selo com a contagem. O histórico dos dois cards registra a relação.
- **Custos e riscos**:
  - Se a ponta do quadro aberto falhar depois de a outra ser gravada (conflito de revisão no quadro aberto), a relação fica de um lado só. Quem vê a ponta sozinha a desfaz pelo card em que ela aparece, e desfazer uma ponta que não existe é aceito.
  - Excluir ou arquivar um card, ou excluir um quadro, não tira as relações que apontam para ele: o link leva a um card que não existe mais.
  - O código e o título guardados ficam velhos quando o card relacionado muda; refazer a relação atualiza a cópia.
- **Gatilho de revisão**: um backend que grave os dois quadros numa transação, ou a necessidade de tipos de relação (bloqueio entre quadros, por exemplo).
