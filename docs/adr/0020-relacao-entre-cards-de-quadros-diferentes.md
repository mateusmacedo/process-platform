# ADR 0020: Relação entre cards de quadros diferentes

- **Status**: Aceito. A gravação e a leitura foram substituídas pelo [ADR 0038](./0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md): o serviço `board` grava as duas pontas numa transação, e a leitura traz a outra ponta como ela está agora, sem cópias. Daqui segue valendo a relação vista nos dois cards, com o link para o outro card.
- **Data**: 2026-11-28

## Contexto

Os quadros do painel eram independentes: cada um era um documento inteiro na API (`PUT /boards/{id}`, com revisão), ou uma chave no `localStorage`. As ligações que existiam (bloqueio, card pai, etapa entregue a um card filho) valem só dentro do mesmo quadro.

O trabalho real cruza quadros. A compra de um notebook existe por causa de uma admissão; uma reclamação de entrega motiva a renegociação do frete e a contratação de um conferente. Sem uma ligação, quem abre um card não chega ao outro e não sabe que ele existe.

A API gravava um documento por chamada, sem gravação de dois quadros numa operação só, e cada quadro podia estar aberto por outra pessoa.

## Decisão

**A relação aparece nos dois cards.** A seção "Relações com outros quadros" do card mostra cada relação com o código, o título e o quadro do outro card, e o link para ele (`/quadro?quadro=<id>&card=<código>`); o card da coluna tem um selo com a contagem.

**A gravação e a leitura são as do [ADR 0038](./0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md).** A tela manda um comando ao serviço `board`, que grava as duas pontas numa transação; a recusa aparece no aviso do quadro. A lista das relações vem do serviço, com a outra ponta como ela está agora.

**A porta é `RelatedBoards`** (`quadro/store/related-boards.ts`): ela lê os cards do outro quadro, de todas as colunas e páginas, para a pessoa escolher com qual card relacionar.

Alternativas que ficaram de fora:

- **Gravar só no card de origem e montar o "citado em" lendo os outros quadros**: uma gravação por relação e nenhuma ponta sozinha, mas a outra ponta só aparece depois de ler todos os quadros. A escolha do usuário foi ver a relação nos dois cards sem leitura extra.
- **A tela gravar as duas pontas, uma depois da outra**: foi o caminho enquanto o painel gravava o quadro como documento inteiro, e deixava a relação de um lado só quando a segunda gravação falhava; saiu com o serviço `board`, que grava as duas numa transação.

## Consequências

- **Ganhos**: cada card mostra as relações dele, com link para o card do outro quadro e um selo com a contagem; a relação existe nas duas pontas ou em nenhuma, e o histórico dos dois cards a registra ([ADR 0038](./0038-relacao-entre-cartoes-nas-duas-pontas-numa-transacao.md)).
- **Custos e riscos**: escolher o card do outro quadro lê os cards dele, página por página; os custos da gravação e da leitura no serviço estão no ADR 0038.
- **Gatilho de revisão**: a necessidade de tipos de relação (bloqueio entre quadros, por exemplo), já listada no ADR 0038.
