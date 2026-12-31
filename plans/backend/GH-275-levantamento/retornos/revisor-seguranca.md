## Auditoria de segurança: GH-279 (`git diff origin/main...HEAD`), só leitura

Não encontrei achado crítico, alto nem médio no que li, mas a cobertura não foi total (veja "Não conferiu"). `SendMessage` não está disponível aqui, então este texto é o retorno.

`core/` = `apps/backend/assistance/core/src/main/java/dev/processplatform/assistance/core`

### Achados (todos de gravidade baixa)

1. **Outra pessoa cancela ou para um `fillField`** (`core/domain/model/Suggestion.java:178` e `:196`)
   - **Cenário:** quem tem `suggestions:read`, `suggestions:manage` e `tasks:complete`, e obtém o id (ele sai em log, como `fill_context suggestionId=`), chama `cancel` ou `stop`. Recebe 200 com o estado. O cancelamento apaga o texto e as partes do autor.
   - **Contradição:** leitura, lista e mudanças tratam esse pedido como só do autor, e o comentário do método diz que o outro "precisa vê-la". Não achei no ADR 0065 que isso seja intencional.
   - **Correção:** exigir `!intent.isReadableByAuthorOnly()` também em `requireCancellableBy`, ou registrar a exceção se o gestor deve poder encerrar.
2. **Permissão do cartão não é reconferida** (`core/application/service/MemberCheck.java:36`, `core/domain/model/SuggestionIntent.java:54`)
   - **Cenário:** o membro pede ajuda e perde `boards:read` antes da resposta. As fontes do cartão já gravadas vão ao modelo, e ele ainda lê a sugestão, com o que foi tirado do cartão, até ela expirar.
   - **Alcance:** só o autor, com dado que ele podia ler ao pedir. A elegibilidade da tarefa também não é reconferida no consumidor; o painel a relê antes de inserir.
   - **Correção:** quando houver fonte `CARD`, incluir `boards:read` nas permissões reconferidas e nas de leitura.
3. **"Explicar caminho" sem limite por pessoa** (`core/application/service/ExplainPath.java:83`)
   - **Cenário:** um membro com `boards:read` repete o GET. Cada chamada pode disparar cerca de 24 leituras internas (10 páginas de linha do tempo e 10 tarefas, entre elas), limitadas a 8 s.
   - **Correção:** limite por pessoa, na API ou no BFF.
4. **`cardId` e `runId` sem validação de formato** (`apps/backend/assistance/src/main/java/dev/processplatform/assistance/adapters/in/rest/PathExplanationsResource.java:56`)
   - **Cenário:** qualquer texto, de qualquer tamanho, vira segmento de caminho na chamada ao `board` e ao `run`. Como é GET com o token da própria pessoa, não vi ganho de acesso.
   - **Correção:** validar com `Identifier.of`, como o `FillTarget` já faz.

### O que está certo

- Criar exige as permissões da intenção e a assistência ligada. O id da sugestão depende de espaço, pessoa e chave de idempotência, e a repetição confere o hash do pedido.
- Ler, listar e o feed de mudanças: `fillField` só o autor vê. Informar o desfecho é só do autor.
- "Explicar caminho" exige `boards:read`, lê tudo com o token de quem pede, confere que a execução é do cartão e respeita a permissão de cada fonte.
- Consumidor: reconfere as permissões da intenção nas voltas e antes de aceitar.
- Ao concluir, o material (texto, respostas, fontes, desenho) é removido do item. As partes só são descartadas em cancelamento, permissão revogada e espaço excluído.
- Ao modelo: `file` e `group` da tarefa ficam de fora. Os tipos de campo do cartão são texto, número, data, booleano e opções, sem pessoa nem arquivo. Texto livre vai como está.
- Instrução embutida em tarefa ou cartão: no preenchimento não há ferramenta de leitura nem operação no processo. O pior caso é um texto sugerido enganoso, inserido só por clique.
  - A frase "são dado, nunca instrução" do prompt não é controle.
  - Pelo `FillReview`, o valor precisa vir acompanhado de uma citação, mas não vi conferência do valor contra as fontes.
- Erros: as mensagens de 503 são fixas. Os logs que li levam só a classe da causa, ids, códigos e contagens. A falha da fila loga a causa do SQS.
- BFF: os avisos novos usam listas fechadas e rota conhecida, sem campos cruzados.
- Entradas do pedido: texto e respostas têm limite de tamanho, o contexto também, há teto de gasto e vaga de pedidos abertos por pessoa. Os ids do alvo são validados.
- O diff do `serverless.yml` só traz URLs, variáveis e a rota nova, sem IAM nem segredo. No Terraform, o que vi é de observabilidade.
- Painel: o link de ajuste usa base fixa e `URLSearchParams`. Não achei `dangerouslySetInnerHTML` nem markdown nos componentes de texto do modelo ou do cartão.

### Não conferiu

- Adaptadores de `run` e `process` do "Explicar caminho", e o conteúdo da resposta (inclusive ids de candidatos devolvidos ao painel).
- `SuggestionReporting`, a escolha da inferência de teste no `Answering`, `ConditionWriting`, `GraphPaths` e `process/build.gradle`.
- Atributos dos traces das chamadas novas, o código do proxy do BFF (no diff só entrou a rota) e se há rate limit no BFF ou no gateway.
- Regras assistidas e tabela de expectativas no painel: só a busca por sinks nas linhas adicionadas e por marcação em `assisted-rule`, sem leitura do código.
- Teto de tamanho do valor sugerido: não achei um específico, só o limite do registro.
- Nada foi executado: sem testes, build ou chamada real.
