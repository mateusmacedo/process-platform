# ADR 0058: Diretório do espaço no `access` e candidatos da tarefa

- **Status**: Aceito
- **Data**: 2026-12-24

## Contexto

A especificação do BPMN descreve quem executa uma atividade como uma pessoa, um grupo, um papel ou cargo da organização ou a organização inteira, e uma tarefa de pessoa pode ter vários donos potenciais. Num espaço de trabalho (o workspace), a plataforma só sabia dizer isso com uma pessoa, um papel ou qualquer membro:

- **O papel dá acesso.** Ele exige ao menos uma permissão. Usá-lo para dizer "o jurídico responde por isto" daria permissão a quem só precisa responder pelo trabalho.
- **A tarefa tinha um responsável só**, e não dava para indicar duas pessoas, ou uma pessoa e um papel.
- **O painel repetia a regra do `task`** para saber por quais tarefas a pessoa responde, com os papéis dela lidos do espaço. Com grupos e cargos, a cópia pediria mais dados no navegador e mais regra em dois lugares.

## Decisão

### O diretório, no `access`

1. **O diretório do espaço é do `access` e não dá permissão.** O serviço já é dono dos membros e dos papéis ([ADR 0021](./0021-identidade-com-cognito-e-servico-access.md)). O diretório guarda duas coisas: agrupamentos, que são grupos (`group`), cargos (`position`) ou unidades (`unit`), cada um com nome e pessoas; e atributos de membro, pares de chave e valor em texto. Ele diz quem responde por um trabalho, e o que a pessoa pode fazer continua vindo dos papéis. Não há hierarquia entre agrupamentos, e a organização não é um tipo: ela é o espaço inteiro. O tipo não muda depois da criação, porque quem cita o agrupamento usa o tipo e o ID. Nenhum outro serviço lê os atributos hoje.
2. **O diretório tem limites e regras fixos.** São até 1000 pessoas por agrupamento, porque elas ficam no item dele e o DynamoDB aceita até 400 KB por item, e até 20 atributos por membro, com valor de até 200 caracteres. A chave do atributo tem o formato das chaves de dado dos processos. Só entra num agrupamento quem é membro do espaço, inclusive com convite pendente. Dois agrupamentos do mesmo tipo não têm o mesmo nome, sem diferenciar maiúsculas (`409 group_name_taken`).
3. **Ele é gravado na tabela do `access`, sem tabela nem índice novo.** O agrupamento é um item na partição do espaço, com versão, e a reserva do nome é outro, na mesma transação que cria, renomeia ou exclui. Os atributos ficam no item do membro. Remover um membro apaga o vínculo e o tira dos agrupamentos numa transação só. A remoção de quem está em mais de 99 agrupamentos é recusada com `409`, porque a transação do DynamoDB aceita 100 ações.
4. **Quem participa do espaço lê o diretório, e só quem tem `workspace:manage` o muda.** O convite pendente ainda não participa. Como o diretório não concede permissão, não vale para ele a regra de só conceder o que se tem. O painel o administra na tela do espaço, e o BFF só repassa as rotas.

   | Rota do `access`                                     | O que faz                                          | Permissão          |
   | ---------------------------------------------------- | -------------------------------------------------- | ------------------ |
   | `POST /workspaces/{id}/groups`                       | Cria um agrupamento                                | `workspace:manage` |
   | `PUT /workspaces/{id}/groups/{groupId}`              | Troca o nome e a lista inteira de pessoas          | `workspace:manage` |
   | `DELETE /workspaces/{id}/groups/{groupId}`           | Exclui, com ou sem pessoas                         | `workspace:manage` |
   | `PUT /workspaces/{id}/members/{personId}/attributes` | Troca todos os atributos do membro                 | `workspace:manage` |
   | `DELETE /workspaces/{id}/members/{personId}`         | Remove o membro, também dos agrupamentos           | `members:manage`   |
   | `GET /workspaces/{id}`                               | Traz os agrupamentos, com as pessoas, e os membros | participar         |
   | `GET /workspaces/{id}/members/{personId}`            | Traz os agrupamentos e os atributos do membro      | participar         |

5. **A mudança do diretório fica no log, e não num fato.** São duas linhas em `INFO`: `directory_group_changed` (agrupamento, tipo, operação e quantas pessoas) e `directory_member_attributes_changed` (só as chaves que mudaram). Nenhuma leva pessoa nem valor de atributo. As linhas escritas durante um pedido levam o espaço e a operação (`workspaceId` e `operationId`), em todas as rotas do `access` que têm o espaço no caminho.

### Os candidatos, no `task`

6. **O `task` lê o diretório por consulta, sem cópia.** Ele usa o `GET /workspaces/{id}/members/{personId}` com o `Bearer` de quem pede ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md) e [ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)), e o agrupamento ganho ou perdido vale no pedido seguinte. Para dizer se a pessoa responde por uma tarefa, ele consulta só quando algum candidato é papel ou agrupamento; a caixa da pessoa consulta sempre. O prazo é de 1 s para conectar e 5 s para responder. O `404` quer dizer "não participa", e outra falha vira `500 internal`, com a causa no log. O `access` não consulta o `task`, então não há ciclo.
7. **A tarefa tem até 20 candidatos, e basta um deles valer para a pessoa responder por ela.** Quem responde e tem `tasks:complete` a assume. O candidato é uma pessoa, um papel, um grupo, um cargo, uma unidade ou qualquer membro (`anyone`), que vem sozinho. A tarefa nasce com os candidatos do desenho, que o `task.dispatched.v1` leva em `candidates`; sem esse campo, ela nasce com o responsável único (`assignee`) ou, sem ele, para qualquer membro. A reatribuição (`tasks:assign`) troca a lista inteira e solta a tarefa de quem a assumiu. Na migração de versão, a tarefa nova herda todos.
8. **A reatribuição confere só as pessoas**, com a mesma consulta. Quem não participa do espaço é recusado com `422 assignee_not_member`, e `fields` traz o ID de cada um. O papel já não era conferido, e o agrupamento segue a mesma regra.
9. **Cada candidato é um lugar da tarefa no índice da caixa (`gsi4`), que já existia.** O primeiro fica no item da tarefa, e a de um candidato só não ganha item a mais. Os demais são itens na partição dela, só com as chaves do índice e o ID. Toda gravação da tarefa regrava os lugares, e a que troca os candidatos apaga os que saíram, na mesma transação; por isso as funções do `task` e do `task-consumer` têm `dynamodb:DeleteItem`. A caixa lê uma partição para a pessoa, uma para cada papel e agrupamento dela e a de qualquer membro, até 4 de cada vez, e entrega cada tarefa uma vez só. O índice é eventual: a tarefa achada só por um desses itens é lida de novo, com leitura forte, e sai se já mudou.
10. **O `task` decide quem responde pela tarefa e devolve o resultado em `eligible`.** Toda tarefa devolvida traz `candidates` e `eligible`, calculado para quem pede pela mesma regra que assume e decide, inclusive na resposta repetida pela `Idempotency-Key`. Ele não diz se a tarefa está livre nem se a pessoa tem `tasks:complete`. O painel usa `eligible` e não repete a regra.
11. **Os fatos levam a lista das chaves.** `task.assigned.v1` e `task.inherited.v1` trazem `candidates`, com chaves como `PERSON#<id>`, `GROUP#<id>` ou `ANYONE`. `task.assigned.v1` traz também `formerCandidates`, as chaves de quem respondia até a troca, quando havia alguém. São fatos internos do `task`, sem esquema em `packages/contracts`. Os gravados antes têm `assignee`, com uma chave: o histórico os devolve como foram gravados, e o painel lê as duas formas.
12. **Os atributos de instância do BPMN saem do que a tarefa já guarda.** `activityState` é derivado do estado da tarefa, e `actualOwner`, de quem a assumiu; nenhum dos dois é gravado. Só a prioridade é dado novo: de 0, a mais alta, a 10, com 5 de padrão, na escala do WS-HumanTask 1.1. A tarefa nasce com a prioridade que a execução calculou pela expressão do desenho (`priority` da tarefa humana e da aprovação) ou, sem ela, com a padrão. Quem tem `tasks:assign` a troca, o que grava o fato `task.prioritized.v1`, e a tarefa migrada a herda.
13. **A lista vazia é de ninguém, e a falta dela é de qualquer membro.** O desenho da tarefa humana e da aprovação diz um ou mais candidatos: pessoa, papel, grupo, cargo, unidade ou o responsável do cartão, que o `run` troca pela pessoa ao abrir. Se o cartão não tem responsável, valem os outros candidatos; se não havia outro, a tarefa abre com a lista vazia. Ela não está na caixa de ninguém, nem quem a distribui pode assumi-la sem antes indicar alguém, e só quem tem `tasks:assign` a vê. O `run-worker` escreve o `WARN` "Tarefa sem candidato", a linha do tempo guarda a lista vazia, o `task.opened.v1` traz `candidateCount` 0 e a medida `UnassignedTasks` conta 1. No vencimento com reatribuição que não dá em ninguém, a etapa reabre para os candidatos dela. Vale para versões publicadas com a semântica 4 em diante. O candidato que não existe mais no diretório não é conferido na abertura: ninguém o satisfaz, e a tarefa não conta como vazia.
14. **O candidato pode sair de uma expressão, e o `run` o acha no diretório ao abrir a tarefa.** No desenho, o candidato troca o `id` por `expression`, uma expressão que dá um texto ou uma lista de textos, e pode ganhar `sameUnitAs`, a expressão que dá uma pessoa: só vale quem também está numa unidade dela. "O gestor da unidade de quem pediu" é o cargo Gestor com `sameUnitAs` igual a `execucao.iniciadaPor`.
    - **O que serve de resultado**: na pessoa, o id ou o e-mail; no papel, no grupo, no cargo e na unidade, o id ou o nome, sem diferenciar maiúsculas.
    - **Sem hierarquia**: o diretório não diz quem manda em quem. Vale quem tem o cargo e está na mesma unidade, e quem está em duas unidades conta nas duas.
    - **Quando consulta**: uma vez, na abertura de cada tarefa que tem um candidato desses, por atividade do `run-worker`, com o token de máquina ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)). A tarefa reaberta no vencimento consulta de novo; a que a migração traz fica com quem tinha. O candidato com `id` e sem recorte segue sem consulta.
    - **O que falta não para a tarefa**: a consulta tenta 5 vezes. Se o `access` recusa o pedido (a falta de resposta é o adendo de 30/12/2026), se a expressão falha ou não dá um texto, se a referência não existe ou se ninguém sobra no recorte, aquele candidato não acrescenta ninguém e os outros valem. O motivo de cada um sai no `WARN` "Candidato incompleto" e no fato `run.candidates-unresolved.v1` da linha do tempo, sem o valor da expressão, que pode ser um e-mail. Sem ninguém no fim, vale o item 13.
    - **O teto**: os 20 primeiros, na ordem do desenho e do diretório; o corte aparece com o motivo `over_limit`.
    - **Na simulação**: ela não consulta o diretório. Mostra a expressão, os valores que ela deu e a pessoa do recorte, com quem simula no lugar de quem iniciou.

Alternativas que ficaram de fora:

- **Papéis como grupos e cargos**: nada novo no `access`, mas todo grupo viraria direito de acesso.
- **Grupos do provedor de identidade**: pelo ADR 0021, ele guarda só os grupos básicos da plataforma e pode ser trocado.
- **Diretório externo, por um conector**: pediria conector e contrato novos, e quem responde dependeria de um sistema de fora.
- **Agrupamentos no vínculo do membro, como os papéis**: a leitura seria barata, mas mudar um agrupamento gravaria um vínculo por pessoa, sem transação única acima de 100.
- **Nome repetido conferido só na leitura**: dois pedidos simultâneos passariam juntos.
- **Atributos no `PUT` do membro**: a mesma rota pediria permissões diferentes conforme o corpo.
- **Recusar a exclusão do agrupamento em uso**: o `access` não sabe das tarefas.
- **Fato com autor e histórico do diretório**: diria quem mudou, mas pede item, rota e tela, e papéis e membros continuariam sem histórico.
- **ID da pessoa na linha de log**: o log passaria a guardar pessoa, e a retenção curta não serve de trilha.
- **Trocar `{id}` por `{workspaceId}` nas rotas do `access`**: mudaria o contrato inteiro só para o log achar o nome; o filtro do log faz a tradução.
- **Índice novo para os candidatos**: um índice não guarda vários valores por item.
- **Ler todas as tarefas do espaço e filtrar**: leria tudo para montar uma caixa.
- **Cópia da tarefa em cada candidato**: dispensaria a segunda leitura, mas repetiria o formulário até 20 vezes na transação, que o DynamoDB limita a 4 MB.
- **Conferir papel e agrupamento na reatribuição**: recusaria na hora o que não existe, mas pede uma consulta maior e um código novo.
- **Manter `assignee` ao lado de `candidates`**: ele mostraria um candidato entre vários.
- **O painel com a regra dos grupos**: a decisão de permissão ficaria em dois lugares.
- **Gravar `activityState` e `actualOwner`**: seriam duas fontes para o mesmo dado.

## Consequências

- **Ganhos**:
  - Dá para indicar um grupo, um cargo, uma unidade ou várias pessoas sem dar permissão a ninguém.
  - A regra de quem responde fica num lugar só, e vale para qualquer cliente da API.
  - Nenhum recurso novo de infraestrutura, e as tarefas e os fatos já gravados continuam legíveis.
- **Custos e riscos**:
  - Ler o espaço ou um membro lê todos os agrupamentos do espaço, sem paginação. O `board`, que usa a rota do membro, paga a mesma leitura. O teto da resposta do `access` no BFF subiu de 1 para 5 MiB, e a leitura de um espaço grande não foi medida.
  - A caixa de quem está em muitos agrupamentos lê mais partições, e cada gravação de uma tarefa com 20 candidatos regrava 19 itens a mais.
  - A conferência de que a pessoa é membro, ao mudar um agrupamento, não é atômica com a gravação. Quem é removido nesse intervalo pode ficar no item: a leitura do espaço não o mostra, mas ele reaparece no agrupamento se voltar ao espaço.
  - Pôr alguém num agrupamento não basta para ele trabalhar na tarefa: sem `tasks:complete` em algum papel, a pessoa responde por ela e não a assume.
  - A tarefa cujos candidatos são só agrupamentos apagados fica sem quem a assuma, e só quem tem `tasks:assign` a vê, para reatribuir.
  - Quem ganha um papel ou agrupamento entre duas páginas da caixa pode receber de novo uma tarefa já entregue; o painel junta as páginas pelo ID.
  - O `eligible` é calculado depois da gravação. Se um candidato é papel ou agrupamento e o `access` cai nesse intervalo, a resposta é `500` com a mudança gravada; repetir com a mesma `Idempotency-Key` devolve a tarefa.
  - `assignee` saiu do pedido e da resposta do `task`, e o painel muda na mesma entrega.
  - O log diz o que mudou no diretório e quando, mas não quem mudou nem quem entrou ou saiu.
- **Gatilho de revisão**:
  - A resposta do mantenedor aos pontos que hoje seguem a opção recomendada: grupo, cargo e unidade como tipos, com a organização valendo o espaço inteiro; o atributo como chave e valor em texto, o formato da chave e a leitura por qualquer membro; a mudança do diretório só no log, sem pessoa; os limites de 1000 pessoas por agrupamento, 20 atributos por membro e 200 caracteres por valor; a reatribuição que não confere papel nem agrupamento; e o nome `activityState`.
  - Cada entrega que mudar quem responde por uma tarefa ou quem lê o diretório: este ADR é revisto no mesmo PR.
  - Um p95 da leitura do espaço ou da caixa que cresça com o número de agrupamentos.

## Adendo (30/12/2026): sem resposta do `access`, a etapa espera

- Sem resposta do `access` (rede, prazo, `401`, `429` ou `5xx`), a etapa não desiste nem abre a tarefa sem os candidatos: ela espera o `access` voltar, sem limite de tempo. A recusa que ele responde continua com as 5 tentativas.
- O `run-worker` repete o `WARN` `Access unavailable` no máximo uma vez a cada 4 minutos por instância, com o número de execuções à espera, e para quando a última sai da espera. O alerta `access-indisponivel` olha os últimos 10 minutos; com 5, ele se apagaria entre duas repetições, com a etapa ainda parada.
