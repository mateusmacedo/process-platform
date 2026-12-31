# Retorno: provas do painel (#379)

Provas do painel (#379): os 5 itens têm teste, todos passaram, nenhum defeito de produto achado. Caminhos a partir de processos/.

1. #278.3: description/description-screen.spec.tsx, "grava como candidato o responsável escolhido na prévia". Escolhe a pessoa no seletor, aplica, grava e confere candidates no rascunho.
2. #278.9: mesmo arquivo, "diz que o fornecedor está fora do ar, sem proposta nem gravação" (mensagem, dois botões, desenho intacto, sem gravação nem repetição). Arquivo: 27/27.
3. #279.2: assisted-rule/model/assisted-rule-model.spec.ts, "keeps the other branch rule and the field visibility rule when swapping the operator". Arquivo: 44/44.
4. #279.3: assisted-rule/assisted-rule.spec.tsx, "undoes and redoes the change without touching anything else in the document". Documento inteiro após aplicar, Ctrl+Z e Refazer. Arquivo: 16/16.
5. #280.6: expectations/expectations-dialog.spec.tsx, "mostra a falha do serviço na linha e a conta como divergência" e "mostra na linha que a simulação não chegou à decisão". Arquivo: 10/10.

Arquivos alterados por mim (4): os quatro acima (a tela de descrever tem os itens 1 e 2).

ATENÇÃO: description/model/materialize.spec.ts aparece modificado e NÃO é meu (estava limpo quando comecei). Alguém mais escreveu na minha área; confira de quem é antes do commit.

Não rodou: typecheck (tsc proibido; o Vitest não confere tipos). Os trechos novos passaram só por Biome e execução.

Estouro de tempo: "grava o pendente com a lista vazia, que sobrevive a reabrir" (teste antigo) levou 5120 ms e falhou uma vez com load ~11; na rodada seguinte, 3746 ms com load 12,5, e passou de novo na última (load 10). A máquina ficou acima de 8 o tempo todo.

Para sua decisão: no 280.6, falha do serviço numa linha com expectativa aparece como "divergência" (é o que verdictOf faz hoje; o teste fixa esse comportamento).
No "limit", exercitei o esgotamento das 20 chamadas (run-expectations.ts:87), não o percurso que termina sem a decisão (linha 42); o texto da linha é o mesmo.

Decisões (opções > escolhida: porquê):

- Lista de pessoas no 278.3: prop nova no kit ou espião em defaultWorkspaceReader > espião com try/finally: o kit não é *.spec e está fora da minha lista.
- Cenário do 279.3: spec novo ou opção otherRules em documentWith > opção: reaproveita o apoio; savedDesign passou a usar savedDocument.
- "limit": documento sem decisão ou simulador que nunca avança > simulador: reaproveita a fixture.
- Os três .spec.tsx/.ts maiores já passavam de ~300 linhas e cresceram; não dividi.
