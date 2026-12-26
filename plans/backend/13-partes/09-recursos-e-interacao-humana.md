# Entrega 13, parte 9 (#164): recursos e interação humana

Primeiro passo da parte: conferência dos requisitos na `main` (commit `8adf06af9`), decisões, desenho e divisão em fatias. Nenhum arquivo versionado foi alterado. O desenho se apoia na base da parte 1 (declarações do processo no documento e no grafo, definição de evento, catálogo de nós 6 e semântica 4).

## Escopo revisto em 25/12/2026

O mantenedor trocou o critério da entrega: em vez da especificação inteira, vale o uso prático em processos internos de empresas. A entrega 13 termina na primeira etapa. A segunda etapa e o que saiu estão na milestone "BPMN: próximas etapas". O desenho abaixo continua valendo como referência; onde ele pede mais do que esta tabela, vale a tabela.

| Fatia | Nome                                                                | Situação       | Pontos | O que fica, ou por que saiu                                                                                                                                                                                                                                                  |
| ----- | ------------------------------------------------------------------- | -------------- | -----: | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 9.1   | Atributos de instância e ciclo de vida da tarefa no task            | Na `main`      |      - | -                                                                                                                                                                                                                                                                            |
| 9.2   | Diretório do espaço e vários donos potenciais na tarefa             | Na `main`      |      - | -                                                                                                                                                                                                                                                                            |
| 9.4   | ResourceRole, Performer, HumanPerformer e PotentialOwner executados | Primeira etapa |      8 | "Qualquer pessoa do Financeiro pode pegar", escolhido no desenho. Fica: um ou mais candidatos (pessoa, papel, grupo, cargo, unidade) na tarefa humana e na aprovação, com o aviso de tarefa sem ninguém. Sai: recursos em toda atividade e o fato novo.                      |
| 9.5   | Atribuição por expressão e atributos de instância nas expressões    | Primeira etapa |      8 | "O gestor da unidade de quem pediu" decide. Fica: a expressão que escolhe quem recebe. Sai: atributos formais da instância nas expressões.                                                                                                                                   |
| 9.8   | implementation, renderings e prioridade da User Task                | Primeira etapa |      5 | Fica: prioridade e assunto definidos no desenho, e as **instruções e o resultado esperado, que o editor já grava e não chegam a quem executa** (desenho da parte 9, linha 91). Sai: `renderings` e `implementation`, porque o formulário dinâmico da entrega 12 já faz isso. |
| 9.3   | Resource e ResourceParameter declarados no processo                 | Fora           |      - | O diretório de pessoas, grupos, cargos e unidades (9.2) já é o cadastro. Perde-se uma camada de nomes entre o desenho e o diretório, e três requisitos da Common Executable. **O agente desta fatia está parado e não deixou nada escrito.**                                 |
| 9.6   | Consulta parametrizada do Resource e ResourceParameterBinding       | Fora           |      - | A expressão da 9.5 cobre os casos que sei dar como exemplo.                                                                                                                                                                                                                  |
| 9.7   | Recursos do Process                                                 | Fora           |      - | "Quem responde pelo processo" é bom de ter, mas nada na plataforma usaria o dado hoje.                                                                                                                                                                                       |
| 9.9   | Manual Task com recursos                                            | Fora           |      - | Sai com a 8.4.                                                                                                                                                                                                                                                               |

## 1. Resumo

- Requisitos da parte: 72. Ausentes: 29. Parciais: 35. Atendidos: 8. O levantamento de 24/12 dizia 29, 33 e 10: 01:01-430 e 07:07-162 passaram a parciais por correção de julgamento, sem mudança de código.
- O que existe: um responsável por atividade de pessoa, gravado como kind e id (`PG/Assignee.java:17`); papel, pessoa ou responsável do cartão (`PG/StepAssignee.java:23`); só na Tarefa humana e na Aprovação (`PG/NodeTypes.java:139`, `PG/NodeTypes.java:148`); caixa de tarefas com assumir e reatribuir.
- O que não existe: Resource, ResourceRole, parâmetros e bindings, expressão de atribuição, grupo, cargo e unidade, prioridade, renderings e implementation.
- Divisão: nove fatias, soma de 75 pontos, contra os 13 registrados para a parte (D31). As duas primeiras não tocam nenhum arquivo do primeiro pacote da parte 1.
- Nenhum requisito ausente ou parcial fecha antes da F1 da parte 1: todos pedem o modelo (declarações, documento, catálogo) ou a edição dele. As fatias 9.1 e 9.2 preparam os serviços e a tela.
- A dependência da parte 8, escrita no plano, só vale para 07:07-139, e há dependência no sentido contrário (seção 5.1).
- A observabilidade foi acrescentada em 24/12/2026, depois da cobrança do mantenedor: a seção 4.11, um item em cada fatia e as decisões D33 a D42. As estimativas não mudam (a conta está na 4.11).
- 42 decisões; 19 pedem o mantenedor e estão marcadas na seção 3. A rule `scope-confirmation` não aceita meta geral como confirmação de escopo, e elas pedem resposta antes da fatia que as usa: D07 e D08 antes da 9.2; D01, D05 e D06 antes da 9.3; D12 antes da 9.4; D09 e D10 antes da 9.5; D16 antes da 9.7; D17 e D18 antes da 9.8. Da observabilidade: D38 antes da 9.2; D39 antes da 9.4; D36 e D42 antes da 9.5; D41 antes da 9.8.

| Fatia | Título                                                              | Requisitos | Execução (suíte) | Pontos | Depende de                                                                         | Arquivos da parte 1 |
| ----- | ------------------------------------------------------------------- | ---------: | ---------------: | -----: | ---------------------------------------------------------------------------------- | ------------------- |
| 9.1   | Atributos de instância e ciclo de vida da tarefa no task            |          4 |                2 |      5 | nada                                                                               | não                 |
| 9.2   | Diretório do espaço e vários donos potenciais na tarefa             |          2 |                2 |     13 | D07 e D08 decididas                                                                | não                 |
| 9.3   | Resource e ResourceParameter declarados no processo                 |         14 |                1 |      8 | F1 da parte 1 (#179): declarations, ItemDefinition e diálogo Definições; D05 e D06 | sim                 |
| 9.4   | ResourceRole, Performer, HumanPerformer e PotentialOwner executados |         12 |                0 |     13 | 9.2 e 9.3; F1                                                                      | sim                 |
| 9.5   | Atribuição por expressão e atributos de instância nas expressões    |         10 |                1 |     13 | 9.4 (e 9.1 para os atributos); D09, D10 e D11                                      | sim                 |
| 9.6   | Consulta parametrizada do Resource e ResourceParameterBinding       |         16 |                6 |      8 | 9.5 (rota de consulta e atividade do worker) e 9.2 (atributos); D08                | sim                 |
| 9.7   | Recursos do Process                                                 |          2 |                1 |      5 | 9.4; D16 e D27                                                                     | sim                 |
| 9.8   | implementation, renderings e prioridade da User Task                |         11 |                0 |      8 | F1 (catálogo 6) e 9.1; D17, D18, D19 e D21                                         | sim                 |
| 9.9   | Manual Task com recursos                                            |          1 |                0 |      2 | parte 8 (#163) e 9.4                                                               | sim                 |
| Total |                                                                     |         72 |               13 |     75 |                                                                                    |                     |

Abreviações de caminho:

| Sigla | Caminho                                                                                  |
| ----- | ---------------------------------------------------------------------------------------- |
| PGT   | `packages/process-graph/src/test/java/dev/processplatform/process/graph`                 |
| PG    | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model`    |
| PGP   | `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/port/out` |
| PD    | `packages/process-document/src/main/java/dev/processplatform/process/document`           |
| PC    | `apps/backend/process/core/src/main/java/dev/processplatform/process/core`               |
| PA    | `apps/backend/process/src/main/java/dev/processplatform/process/adapters`                |
| RC    | `apps/backend/run/core/src/main/java/dev/processplatform/run/core`                       |
| RA    | `apps/backend/run/src/main/java/dev/processplatform/run/adapters`                        |
| RW    | `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker`                   |
| RP    | `packages/run-persistence/src/main/java/dev/processplatform/run/persistence`             |
| TC    | `apps/backend/task/core/src/main/java/dev/processplatform/task/core`                     |
| TA    | `apps/backend/task/src/main/java/dev/processplatform/task/adapters`                      |
| TQ    | `apps/backend/task/consumer/src/main/java/dev/processplatform/task/consumer`             |
| TP    | `packages/task-persistence/src/main/java/dev/processplatform/task/persistence`           |
| AC    | `apps/backend/access/core/src/main/java/dev/processplatform/access/core`                 |
| AA    | `apps/backend/access/src/main/java/dev/processplatform/access/adapters`                  |
| BFF   | `apps/backend/backoffice-bff/cmd/backoffice-bff`                                         |
| CT    | `packages/contracts`                                                                     |
| TF    | `infra/terraform/envs/local`                                                             |
| FE    | `apps/frontend/backoffice/src/app/(painel)/processos`                                    |
| SH    | `apps/frontend/backoffice/src/shared`                                                    |
| BO    | `apps/frontend/backoffice`                                                               |
| E2E   | `apps/frontend/backoffice-e2e/src`                                                       |
| GUIA  | `docs/guides/observabilidade-de-recurso-novo.md`                                         |
| OX    | `packages/outbox/src/main/java/dev/processplatform/outbox`                               |
| RE    | `packages/rest-errors/src/main/java/dev/processplatform/rest/errors`                     |
| OB    | `infra/terraform/modules/observability-stack`                                            |
| RWT   | `apps/backend/run/worker/src/test/java/dev/processplatform/run/worker`                   |
| TPT   | `packages/task-persistence/src/test/java/dev/processplatform/task/persistence`           |

As linhas `L` são do texto da especificação (`tmp/bpmn-13/bpmn-spec/bpmn-2.0-formal-2011-01-03.txt`). `WSHT 1.0` e `WSHT 1.1` são as linhas dos textos do WS-HumanTask 1.0 (junho de 2007, o que o BPMN lista como referência não normativa) e 1.1 (OASIS Committee Specification 01, 17/08/2010), baixados em 24/12/2026 e convertidos em texto; as cópias ficaram fora do repositório (seção 7).

## 2. Conferência do estado na `main`

Como foi feita:

1. A conferência desta parte (`conferencia-09/conferencia.json`) foi usada como base: 72 requisitos, 219 citações de código e 171 trechos da especificação conferidos por script, sem divergência.
2. Para o desenho foram lidos ainda: o domínio e os adaptadores do `task`, o `access` (papel, membro, rotas), o repasse do BFF, o despacho do `run` (projeção, workflow, outbox), o contrato `task.dispatched.v1`, a tabela do `task` no Terraform e o painel (responsável, caixa e elegibilidade).
3. Não achei erro na conferência. Um fato dela muda o desenho e está destacado abaixo (instruções que não chegam à tarefa).

| Grupo                   | O que existe                                                                        | Citação                                                                                                                                                                                                                                                                                                                                                                                                                 | O que falta                                                    |
| ----------------------- | ----------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------- |
| Responsável no modelo   | um valor com kind e id; a existência não é conferida                                | `PG/Assignee.java:17` `public record Assignee(String kind, String id) {`; `PG/Assignee.java:15` `pessoa não é conferida aqui.`; `PD/DocumentValues.java:194` `return new Assignee(path.member("kind").text(assignee.get("kind")),`                                                                                                                                                                                      | lista de ResourceRole, id, documentação, referência a Resource |
| Onde o responsável vale | Tarefa humana e Aprovação; o da compensação também na automática e no envio         | `PG/NodeTypes.java:139` `private static NodeType humanTask() {`; `PG/NodeTypes.java:148` `private static NodeType approval() {`; `PG/NodeField.java:79` `COMPENSATION_ASSIGNEE("compensationAssignee", FieldType.ASSIGNEE,`                                                                                                                                                                                             | toda Activity e o Process                                      |
| Papel descritivo        | texto livre, com o nome da raia como reserva                                        | `PG/NodeField.java:25` `ROLE("role", FieldType.TEXT, "Papel responsável", "papel"),`; `PG/RunCompiler.java:114` `private static String roleOf(Level level, Node node) {`                                                                                                                                                                                                                                                | não atribui a tarefa                                           |
| Grafo                   | nós, ligações e raias                                                               | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`; `PG/Lane.java:9` `public record Lane(String id, String name) {`                                                                                                                                                                                                                                                       | recursos do Process                                            |
| Validação               | só o valor do responsável                                                           | `PC/domain/model/FieldRules.java:105` `private static List<ValidationIssue> invalidAssignee(Node node) {`; `PA/out/rest/AccessClient.java:26` `@Path("/me")`                                                                                                                                                                                                                                                            | regras de Resource e de rendering                              |
| Despacho                | o responsável do cartão vira pessoa ou fica vazio                                   | `RW/adapters/in/engine/EffectViews.java:56` `assigneeOf(open.assignee(), cardAssignee),`; `RW/adapters/in/engine/EffectViews.java:144` `static AssigneeView assigneeOf(StepAssignee assignee, String cardAssignee) {`                                                                                                                                                                                                   | vários candidatos e consulta                                   |
| Contrato                | `assignee` com kind person ou role, objeto fechado                                  | `CT/schemas/task.dispatched.v1.json:467` `"assignee": {`; `CT/schemas/task.dispatched.v1.json:482` `"additionalProperties": false`                                                                                                                                                                                                                                                                                      | candidatos, prioridade, apresentação                           |
| Task: responsável       | pessoa, papel ou qualquer membro                                                    | `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`; `TQ/adapters/in/queue/Dispatches.java:65` `return TaskAssignee.anyone();`                                                                                                                                                                                                                                                              | grupo, cargo, unidade, conjunto e vazio                        |
| Task: caixa             | uma chave de responsável por tarefa no gsi4                                         | `TP/TaskItem.java:78` `item.put("gsi4pk",`; `TC/application/service/ListMyTasks.java:67` `assignees.add(TaskAssignee.role(role));`; `TP/TaskInbox.java:38` `final class TaskInbox {`                                                                                                                                                                                                                                    | várias chaves por tarefa                                       |
| Task: assumir e decidir | elegível, assume, decidir assume, reatribui                                         | `TC/domain/model/HumanTask.java:239` `public boolean isEligible(Caller caller) {`; `TC/domain/model/HumanTask.java:257` `public Change<HumanTask> claim(Caller caller, Authorship by) {`; `TC/domain/model/HumanTask.java:547` `WHY: decidir assume a tarefa; quem já a tinha assumido guarda o instante`; `TC/domain/model/HumanTask.java:296` `public Change<HumanTask> reassign(TaskAssignee next, Authorship by) {` | sem lacuna para o claim                                        |
| Access                  | papel com ao menos uma permissão; membro com papéis                                 | `AC/domain/model/Role.java:25` `if (permissions.isEmpty()) {`; `AC/domain/model/Membership.java:15` `public record Membership(WorkspaceId workspace, PersonId person,`; `AA/in/rest/WorkspaceDetailsResponse.java:7` `public record WorkspaceDetailsResponse(String id, String name,`                                                                                                                                   | grupo, cargo, unidade, atributos de membro                     |
| Painel                  | quatro formas de responsável; assumir e reatribuir; regra de elegibilidade repetida | `FE/properties/assignee-field.tsx:20` `const MODES: readonly ChoiceOption<AssigneeMode>[] = [`; `FE/tarefas/task-table.tsx:139` `label="Assumir"`; `FE/tarefas/task-table.tsx:164` `label="Reatribuir"`; `SH/process/task-handling.ts:54` `export function eligibilityOf(params: ViewedTaskParams): Eligibility {`                                                                                                      | diretório, resources, prioridade, apresentação                 |
| Conformidade e e2e      | dois casos da parte; e2e de atribuição por papel                                    | `PGT/conformance/HumanTaskCases.java:30` `new ConformanceCase("07:07-140",`; `PGT/conformance/HumanTaskCases.java:33` `new ConformanceCase("07:07-239",`; `PGT/conformance/ConformanceCases.java:25` `HumanTaskCases.all(),`; `E2E/process-task-assignment.spec.ts:85` `quem tem o papel vê a tarefa na caixa, assume e decide`                                                                                         | casos dos outros requisitos de execução                        |

Fatos que pesam no desenho:

- **Instruções e resultado esperado não chegam à tarefa.** O editor os grava (`PG/NodeField.java:27`), e o formulário despachado passa `null` como descrição (`RW/adapters/in/engine/EffectViews.java:229` `item == null ? null : new ItemView(item.index(), item.value()), null);`). O `TaskForm` já tem `description` (`TC/domain/model/TaskForm.java:40` `Optional<Item> item, Optional<String> description) {`), hoje usada só pela compensação.
- **Campo novo no formulário muda o que uma execução aberta reenvia.** `RW/adapters/in/engine/EffectViews.java:237` `WHY: toda versão compilada dá chave aos campos; levá-la sempre mudaria o`. Todo campo novo do despacho só aparece quando existe.
- **Vazio hoje quer dizer qualquer membro.** Sem `assignee`, o consumidor cria a tarefa para qualquer um (`TQ/adapters/in/queue/Dispatches.java:65` `return TaskAssignee.anyone();`). O conjunto vazio de L7710 precisa ser explícito no contrato.
- **O run já chama o `process` com token de máquina** (`RW/adapters/out/rest/ProcessClient.java:20` `@OidcClientFilter`), e o endereço vem do SSM (`TF/services/services.auto.tfvars:59` `PROCESS_BASE_URL = "process/api/base-url"`); o escopo do client do run é só de leitura de processos (`TF/platform/identity.tf:49` `run = { scopes = ["process-platform-services/processes.read"] }`).

## 3. Decisões

Cada decisão traz as opções, a recomendada (Escolhida), o porquê e a fonte. Nenhuma está tomada: a recomendada vale enquanto o mantenedor não responder e depois de registrada no relatório de decisões da entrega. O arquivo `decisoes-09.md` tem o mesmo conteúdo no formato do relatório.

### 3.1 Pontos em que o texto da especificação pede decisão

A lista da parte marca um (D01). D02 a D04 são contradições ou lacunas do texto achadas neste passo.

#### D01. 03:03-082: ResourceParameter herda de BaseElement ou de RootElement

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O texto diz que o ResourceParameter herda os atributos de BaseElement pela relação com RootElement; o XSD estende tBaseElement.
- **Opções**:
  - A. Seguir o XSD: ResourceParameter é BaseElement e só existe dentro de um Resource. Ganha: coincide com o XSD e com o metamodelo. Perde: contraria a segunda metade da frase do texto.
  - B. Tratar como RootElement: parâmetro declarado nas definições e reusado por vários Resources. Ganha: segue a frase. Perde: o XSD do resource só admite resourceParameter como filho.
- **Escolhida**: A (recomendada).
- **Por quê**: É o único dos dois que o XSD permite gravar, e a diferença não muda a execução.
- **Fonte**: L5304 e a linha seguinte; L5606; L5595.

#### D02. O XSD de HumanPerformer exige um elemento peopleAssignment que o texto não define

- **Questão**: tHumanPerformer pede peopleAssignment (um, obrigatório), e tPotentialOwner estende tHumanPerformer. Não há definição do elemento no texto extraído.
- **Opções**:
  - A. Não ter peopleAssignment no modelo, e aceitar a ausência numa importação futura. Ganha: o exemplo do próprio texto não usa o elemento. Perde: não valida estritamente o XSD.
  - B. Exigir o elemento. Perde: não há o que gravar nele.
- **Escolhida**: A (recomendada).
- **Por quê**: O exemplo de PotentialOwner do capítulo 10 usa resourceRef e binding, sem peopleAssignment.
- **Fonte**: L8246; L8356 e L8361. A busca por peopleAssignment no texto extraído acha só essa linha do XSD.

#### D03. resourceRef e resourceAssignmentExpression juntos

- **Questão**: A tabela diz que um não deveria (should not) vir com o outro, e o XSD os põe em xsd:choice.
- **Opções**:
  - A. A publicação recusa os dois juntos. Ganha: segue o XSD e não inventa precedência. Perde: é mais estrito que o should.
  - B. Aceitar os dois e dar precedência a um. Perde: nenhuma fonte define a precedência.
- **Escolhida**: A (recomendada).
- **Por quê**: O rascunho continua aceitando qualquer combinação; só a publicação exige uma das duas.
- **Fonte**: L7672; L9561.

#### D04. O name de um ResourceRole tem efeito de execução?

- **Questão**: O XSD de ResourceRole não declara name; o metamodelo do levantamento declara (pergunta tarefas-lacos-recursos#48).
- **Opções**:
  - A. Gravar o name como rótulo, mostrado na tela, sem efeito na execução. Ganha: aceita as duas fontes. Perde: atributo fora do XSD do texto.
  - B. Não ter name. Perde: descarta atributo do metamodelo, e uma importação o perderia.
- **Escolhida**: A (recomendada).
- **Por quê**: Nenhuma regra do texto lê o name de um ResourceRole.
- **Fonte**: `tmp/bpmn-13/bpmn-metamodel/bpmn.json:2694` `"name": "name",`; L9561.

### 3.2 Perguntas em aberto e escolhas de desenho

#### D05. Onde mora o Resource

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Resource é RootElement. A plataforma tem dois precedentes: definições no documento do processo (D08 da parte 1) e cadastros do espaço referenciados pelo id, como as conexões.
- **Opções**:
  - A. No documento do processo, em declarations.resources, junto do ItemDefinition. Ganha: a versão publicada é autossuficiente, e o tipo do parâmetro aponta um ItemDefinition do mesmo documento. Perde: o mesmo recurso se repete entre processos.
  - B. Cadastro do espaço, como as conexões. Ganha: uma fonte só, com tela própria. Perde: o ItemDefinition é do processo (o parâmetro ficaria só com tipos simples), e a versão publicada passa a mudar quando o cadastro muda.
- **Escolhida**: A (recomendada).
- **Por quê**: Segue a decisão já adotada para os outros RootElement desta entrega e mantém o tipo do parâmetro junto do que ele referencia.
- **Fonte**: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:145` e `plans/backend/13-relatorio-de-decisoes.md:516` `Adotada a opção recomendada em cada um`; `docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md:19` `catálogo de atividades e conexões do workspace`; L5269.

#### D06. Como o Resource abstrato chega às pessoas

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A definição de um Resource é abstrata, e o texto deixa a implantação fora do escopo. A plataforma precisa dizer onde fica a ligação com as pessoas.
- **Opções**:
  - A. Cada Resource declara uma origem no documento (papel, grupo, cargo, unidade, pessoa, responsável do cartão, o espaço inteiro ou nenhuma). Quem compõe a origem muda sem republicar. Ganha: um lugar só, igual ao responsável de hoje, que grava o id do papel. Perde: trocar a origem pede versão nova.
  - B. Ligação (binding) por Resource guardada no espaço, trocável sem publicar. Ganha: troca sem versão nova. Perde: dois lugares, um agregado e uma tela a mais, e a versão publicada muda de comportamento.
- **Escolhida**: A (recomendada).
- **Por quê**: A composição de um papel já muda sem republicar, a de um grupo mudaria do mesmo jeito, e a versão continua dizendo de onde vêm as pessoas.
- **Fonte**: `PG/Assignee.java:17` `public record Assignee(String kind, String id) {`; L5272; L7708 e a linha seguinte (implantação fora do escopo).

#### D07. Formas de Performer: grupo, cargo, unidade e organização

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O texto cita indivíduo, grupo, papel ou cargo organizacional e organização. A plataforma só tem pessoa e papel, e o papel exige ao menos uma permissão.
- **Opções**:
  - A. O access ganha um diretório do espaço: agrupamentos do tipo grupo, cargo ou unidade, com membros; a organização é o espaço inteiro (o qualquer membro de hoje). Ganha: as formas do texto sem dar direito de acesso a quem só está num grupo. Perde: agregado, rotas e telas novos no access.
  - B. Usar os papéis como grupo e cargo. Ganha: nada novo. Perde: grupo vira direito de acesso, porque o papel não existe sem permissão.
  - C. Grupos do provedor de identidade. Perde: o ADR 0021 guarda no provedor só os grupos básicos da plataforma.
- **Escolhida**: A (recomendada).
- **Por quê**: É a única opção que separa quem responde pelo trabalho de quem tem permissão. Sem hierarquia de unidades, que o texto não pede.
- **Fonte**: L7729 e a linha seguinte; L7389; `AC/domain/model/Role.java:25` `if (permissions.isEmpty()) {`; `docs/adr/0021-identidade-com-cognito-e-servico-access.md:37` `O Cognito é o provedor de identidade de hoje, e é trocável.`.

#### D08. O que os ResourceParameters filtram

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Os parâmetros formam uma consulta a um diretório organizacional, com binding por atividade, uso opcional e sobreposição na implantação.
- **Opções**:
  - A. Atributos de membro (chave e valor) no access. Cada parâmetro filtra o atributo de mesmo nome, ou o mapeado na origem; a origem pode fixar um valor que sobrepõe o informado; parâmetro sem atributo mapeado não é usado. Ganha: cobre o exemplo do texto e o MAY usar zero ou mais e sobrepor. Perde: só igualdade.
  - B. Predicado CEL sobre os atributos, escrito no Resource. Ganha: qualquer condição. Perde: segunda superfície de expressão, e o predicado precisa dos atributos de todos os membros.
  - C. Consulta a um diretório externo por conector HTTP. Perde: conector e contrato novos, e o resultado passa a depender de sistema fora da plataforma.
- **Escolhida**: A (recomendada).
- **Por quê**: É a regra mais simples que executa a consulta do texto de ponta a ponta, com tela.
- **Fonte**: L5279 e a linha seguinte; L7708; L8315.

#### D09. Onde e quando a consulta do Resource roda

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A consulta é avaliada para determinar o conjunto atribuído, e a consulta que falha vale conjunto vazio.
- **Opções**:
  - A. Na ativação da etapa, o worker do run lê o access com o token de máquina e grava os candidatos na tarefa; referências simples a papel, grupo, cargo e unidade continuam resolvidas na leitura, como hoje. Ganha: avaliar e falhar ao pé da letra, e resolver e-mail e nome vindos de expressão. Perde: o cliente de máquina do run ganha leitura no access, e o resultado da consulta parametrizada é o do momento da ativação.
  - B. O task avalia a cada pedido, com o token de quem chama. Ganha: sempre atual, sem chamada nova. Perde: não existe consulta que falhou, e e-mail ou nome só se resolvem no token de cada pessoa.
  - C. O consumidor do task consulta ao abrir a tarefa. Perde: mais um cliente de máquina, e a falha some da linha do tempo da execução.
- **Escolhida**: A (recomendada).
- **Por quê**: É o momento que o texto e o WS-HumanTask descrevem, e o ADR 0033 já prevê leitura com credencial do serviço para o que roda sem pessoa.
- **Fonte**: L7709 e L7710; WSHT 1.0 L1892; L20032; `docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md:18` `O que roda sem pessoa`; `apps/backend/AGENTS.md:32` `Serviço pode consultar serviço; operação entre eles, só por mensagem`; `RW/adapters/out/rest/ProcessClient.java:20` `@OidcClientFilter`.

#### D10. Consulta que falha, expressão que erra e conjunto vazio

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O que acontece com a tarefa quando não sobra candidato. Hoje o cartão sem responsável deixa a tarefa de qualquer membro.
- **Opções**:
  - A. A tarefa nasce sem candidato: só quem tem tasks:assign a vê e indica o responsável; a linha do tempo registra a falha. Falha transitória é repetida com limite antes de valer como vazio. Ganha: segue o texto e o WS-HumanTask. Perde: a tarefa para até alguém indicar.
  - B. Abrir incidente na execução. Perde: o texto não trata a consulta vazia como erro.
  - C. Qualquer membro, como o cartão sem responsável de hoje. Perde: contraria o conjunto vazio.
- **Escolhida**: A (recomendada).
- **Por quê**: Vale só para os resources novos; o campo assignee das versões publicadas continua como está.
- **Fonte**: L7710 e a linha seguinte; WSHT 1.0 L1894; `RW/adapters/in/engine/EffectViews.java:144` `static AssigneeView assigneeOf(StepAssignee assignee, String cardAssignee) {`; `TQ/adapters/in/queue/Dispatches.java:65` `return TaskAssignee.anyone();`.

#### D11. Que tipo a expressão de atribuição devolve

- **Questão**: A expressão precisa devolver tipos ligados a Resource, como Users ou Groups, e o CEL devolve texto, número, lista ou objeto.
- **Opções**:
  - A. A ResourceAssignmentExpression declara resultType (person, role, group, position ou unit) e devolve texto ou lista de textos: id ou e-mail para pessoa, id ou nome para os demais. Ganha: tipo declarado e conferido na publicação. Perde: um campo a mais na tela.
  - B. Textos com prefixo, como role:<id>. Perde: o tipo só aparece em execução.
  - C. Lista de objetos {kind, id}. Perde: quem modela monta objeto em CEL.
- **Escolhida**: A (recomendada).
- **Por quê**: Os dados do processo trazem e-mail ou nome, e não o id interno.
- **Fonte**: L7685 e a linha seguinte.

#### D12. Semântica de Performer, HumanPerformer e PotentialOwner

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Perguntas 07-268, 07-270 e tarefas-lacos-recursos#50: diferença de execução entre os três, união e precedência, e quem precisa assumir.
- **Opções**:
  - A. União de todos os papéis humanos, sem precedência; na tarefa de usuário todos são candidatos; com um único candidato pessoa, a tarefa nasce assumida por ela; nos demais casos assume-se (ou decide-se, que assume). O tipo do papel fica gravado e mostrado. Ganha: atribui todos à subclasse, e o dono único fica reservado. Perde: Performer e HumanPerformer não se comportam diferente, porque o texto não descreve diferença.
  - B. Todos exigem assumir. Ganha: uma regra só. Perde: ignora a reserva do dono potencial único.
  - C. Performer e HumanPerformer só informativos; só PotentialOwner age. Perde: o texto diz que o Performer executa a atividade.
- **Escolhida**: A (recomendada).
- **Por quê**: A reserva do dono único vale só para os resources novos; o responsável de hoje continua sem assumir sozinho.
- **Fonte**: L7687; L7729; L7732; L8167; L8182 e a linha seguinte; WSHT 1.0 L1899; WSHT 1.1 L2994; `TC/domain/model/HumanTask.java:547` `WHY: decidir assume a tarefa; quem já a tinha assumido guarda o instante`.

#### D13. Que atividades têm resources e o que fazem numa atividade automática

- **Questão**: resources é atributo de toda Activity, e não há comportamento específico para a automática (pergunta 07-271).
- **Opções**:
  - A. Toda atividade tem resources (etapa, tarefa humana, aprovação, tarefa automatizada, envio, para cada, subprocesso e as novas das partes 1 e 8). Fora da User Task e da Manual Task, os recursos são avaliados, gravados na execução e mostrados, sem abrir tarefa. Ganha: atributo em toda Activity, sem comportamento inventado. Perde: na automática é informação.
  - B. Só nas tarefas de pessoa. Perde: contraria o atributo de Activity.
- **Escolhida**: A (recomendada).
- **Por quê**: O campo entra no helper de atividade do catálogo, e os tipos novos o herdam.
- **Fonte**: L7560; `PG/NodeTypes.java:294` `private static NodeType activity(NodeKind kind, OutputMode output,`.

#### D14. Recurso que não é humano

- **Questão**: Os Resources podem ser humanos ou qualquer outro recurso atribuído à atividade (pergunta 07-265).
- **Opções**:
  - A. Resource sem origem é o próprio recurso atribuído (equipamento, sistema): aparece na execução e não pode ser papel humano nem dono potencial. Ganha: atende o texto sem cadastro novo. Perde: sem cadastro de equipamento com situação própria.
  - B. Cadastro de recursos não humanos no access. Perde: o access é o serviço de identidade e autorização.
- **Escolhida**: A (recomendada).
- **Por quê**: O texto não descreve comportamento para o recurso não humano além de ser atribuído.
- **Fonte**: L5269 e a linha seguinte.

#### D15. O campo Responsável de hoje e a lista de resources

- **Questão**: Os documentos publicados gravam assignee com kind e id; o BPMN pede uma lista de ResourceRole com referência a Resource.
- **Opções**:
  - A. O catálogo continua lendo assignee; o editor grava resources e converte o assignee do rascunho no primeiro salvamento, criando o Resource de origem igual; a publicação recusa os dois no mesmo bloco; as versões publicadas ficam como estão. Ganha: nenhum documento publicado muda. Perde: o compilador tem dois caminhos de leitura, e o rascunho convertido e publicado de novo passa a seguir D10 (cartão sem responsável não tem candidato) e D12 (pessoa única nasce como dona).
  - B. Migrar os documentos publicados. Perde: a versão publicada é imutável.
  - C. Manter assignee e somar resources. Perde: duas formas de dizer a mesma coisa na tela.
- **Escolhida**: A (recomendada).
- **Por quê**: O responsável da reatribuição por vencimento e o da compensação são extensões da plataforma e continuam como Assignee, ganhando grupo, cargo e unidade.
- **Fonte**: `PG/Assignee.java:17` `public record Assignee(String kind, String id) {`; `PG/NodeField.java:79` `COMPENSATION_ASSIGNEE("compensationAssignee", FieldType.ASSIGNEE,`; `PG/RunStep.java:332` `public StepAssignee assignee() {`.

#### D16. Efeito de Process.resources

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Quem executa ou responde pelo Process, sem determinar os recursos das atividades (pergunta 08-331).
- **Opções**:
  - A. Avaliado no início da execução, gravado e mostrado; não é herdado pelas atividades e não dá permissão. Ganha: segue o texto, e a autorização continua no access. Perde: o responsável pelo processo não ganha ação nenhuma.
  - B. O responsável pelo processo indica responsáveis das tarefas da instância, como o administrador do WS-HumanTask. Ganha: operação sem tasks:assign. Perde: muda a autorização sem o BPMN pedir.
- **Escolhida**: A (recomendada).
- **Por quê**: O texto só define quem responde; permissão continua sendo do access.
- **Fonte**: L7389 a L7393; WSHT 1.1 L3043.

#### D17. Atributo implementation da User Task

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Valores válidos: ##unspecified (padrão), ##WebService ou o URI de outra tecnologia, como a do WS-HumanTask.
- **Opções**:
  - A. Aceitar todo valor e executar com o serviço task. Ganha: nunca recusa. Perde: a versão publicada declara uma tecnologia que ninguém cumpre.
  - B. O rascunho aceita todo valor; a publicação aceita ##unspecified e ##WebService (a API do task é o serviço web da plataforma) e recusa outro URI com o motivo. Ganha: nada publicado promete o que não roda, e dá para ampliar depois sem quebrar versão. Perde: o exemplo do WS-HumanTask não publica, e ler ##WebService como a API REST é interpretação da plataforma.
  - C. Gerenciador de tarefas externo pela integração: o URI leva a um webhook na abertura e a um evento de entrada que conclui. Ganha: outra tecnologia de verdade. Perde: tipos novos no integration.
  - D. Implementar o protocolo WS-HumanTask. Perde: custo de um produto à parte.
- **Escolhida**: B (recomendada).
- **Por quê**: É a escolha que dá para desfazer: ampliar o que a publicação aceita não muda versão já publicada.
- **Fonte**: L8120 e L8122; L8136.

#### D18. O que são as renderings

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Ponto de extensão para desenhar a tarefa; opcional, um ou mais métodos; conteúdo não definido; idioma opaco.
- **Opções**:
  - A. renderings é uma lista. A plataforma desenha o formulário dos campos (padrão, sem item na lista) e o tipo presentation (name, subject, description por idioma e presentationParameters, como o WS-HumanTask); tipo desconhecido é guardado e ignorado. Ganha: extensão, vários métodos e idioma. Perde: só dois tipos desenhados.
  - B. Só o formulário e um texto livre. Perde: não há vários métodos nem idioma.
- **Escolhida**: A (recomendada).
- **Por quê**: A tarefa roda mesmo quando a plataforma não desenha um dos métodos.
- **Fonte**: L8157; L8158 e a linha seguinte; L8163; WSHT 1.1 L1857.

#### D19. Nomes do WS-HumanTask e o que chega à tarefa

- **Questão**: Quem estende os atributos da User Task deveria usar os do WS-HumanTask. Hoje instructions e expectedResult são gravados e não chegam à tarefa.
- **Opções**:
  - A. A apresentação nova usa name, subject, description e priority; no rascunho o editor converte instructions em description; expectedResult e dueIn seguem como extensões; a versão já publicada continua sem instruções na tarefa. Ganha: segue o SHOULD sem mexer no que está publicado. Perde: quem já publicou só vê as instruções publicando de novo.
  - B. Passar a enviar as instruções também das versões publicadas. Ganha: corrige o que se perde hoje. Perde: muda o comportamento de versão publicada e o formulário de execução em andamento.
  - C. Renomear os campos existentes. Perde: quebra os documentos gravados.
- **Escolhida**: A (recomendada).
- **Por quê**: Comportamento novo vale para versões publicadas depois.
- **Fonte**: L8131; `RW/adapters/in/engine/EffectViews.java:229` `item == null ? null : new ItemView(item.index(), item.value()), null);`; `RW/adapters/in/engine/EffectViews.java:237` `WHY: toda versão compilada dá chave aos campos; levá-la sempre mudaria o`; `TC/domain/model/TaskForm.java:40` `Optional<Item> item, Optional<String> description) {`.

#### D20. Ciclo de vida da User Task além de assumir

- **Questão**: O BPMN pede um task manager, distribuição, assumir e concluir. Delegar e suspender são do WS-HumanTask (pergunta 07-245).
- **Opções**:
  - A. Manter abrir, assumir, devolver, reatribuir e decidir. Ganha: é o que o BPMN exige. Perde: não há delegar nem suspender.
  - B. Acrescentar delegar, encaminhar e suspender. Perde: escopo sem requisito na lista.
- **Escolhida**: A (recomendada).
- **Por quê**: Essas operações só valeriam se a plataforma implementasse o WS-HumanTask (D17, opção D).
- **Fonte**: L8111; L8182 e a linha seguinte.

#### D21. taskPriority: origem e escala

- **Questão**: O BPMN só diz que o atributo devolve um inteiro. O WS-HumanTask 1.0, citado pelo BPMN, e o 1.1 da OASIS divergem na escala.
- **Opções**:
  - A. Campo priority (expressão CEL que devolve inteiro) no desenho; escala de 0 a 10, 0 a mais alta, 5 quando falta, como o 1.1; quem tem tasks:assign altera na tela. A caixa mostra e filtra, sem mudar a ordem das páginas. Ganha: escala fechada. Perde: difere do 1.0.
  - B. Como o 1.0: inteiro sem teto e sem padrão. Ganha: é a referência citada. Perde: sem prioridade vira um terceiro estado em toda tela.
- **Escolhida**: A (recomendada).
- **Por quê**: A frase que manda usar o WS-HumanTask fala da especificação da OASIS, que é a 1.1; a lista de referências que cita a 1.0 é a não normativa.
- **Fonte**: WSHT 1.1 L1770; WSHT 1.0 L1157; WSHT 1.0 L2236; L1791; L1912; L8131; L8152.

#### D22. Como as expressões leem os atributos de instância

- **Questão**: actualOwner, taskPriority e state precisam ser lidos. As chaves de etapas são nomes de campo que o modelador escolhe.
- **Opções**:
  - A. Raiz nova atividades.<chave>.actualOwner, taskPriority e state. Ganha: não colide com campo, e a parte 14 pode expor getActivityInstanceAttribute sobre o mesmo dado. Perde: não é o nome da função XPath.
  - B. Chaves novas dentro de etapas.<chave>. Perde: quebra processo que já tem campo com esse nome, porque só saida e parecer são reservadas.
  - C. Implementar já getActivityInstanceAttribute. Perde: é requisito da parte 14 e depende da decisão dela sobre XPath.
- **Escolhida**: A (recomendada).
- **Por quê**: actualOwner é a pessoa que decidiu, que o run já registra.
- **Fonte**: `PG/DataKeys.java:24` `public static final List<String> STEP_DATA = List.of(EXIT, NOTE);`; `PGP/ExpressionEngine.java:25` `String STEPS_ROOT = "etapas";`; L10644; `RC/domain/model/Decision.java:23` `Optional<String> note, Optional<String> exception, Actor decidedBy,`.

#### D23. Valores de state da instância

- **Questão**: A User Task herda o state da Activity, com os valores do ciclo de vida; o task tem estados próprios.
- **Opções**:
  - A. Derivar do estado da tarefa: open e blocked valem Active; decided vale Completed (volta a Active se o workflow recusar); superseded, closed e expired valem Terminated; a espera que perde no gateway por eventos vale Withdrawn (parte 7). Ganha: usa os nomes do ciclo sem estado novo. Perde: Completing e Failing não aparecem na tarefa.
  - B. Gravar o ciclo completo na tarefa. Perde: o task não recebe a conclusão da atividade.
- **Escolhida**: A (recomendada).
- **Por quê**: O task já guarda o motivo do encerramento.
- **Fonte**: L8149; L19973; L19979; `TC/domain/model/TaskState.java:13` `OPEN("open"),`.

#### D24. Quem calcula se a pessoa responde pela tarefa

- **Questão**: O painel hoje repete a regra do task. Com grupos, cargos e filtros, a repetição pediria mais dados no navegador.
- **Opções**:
  - A. O task devolve eligible em cada tarefa, e o painel deixa de repetir a regra. Ganha: decisão de permissão num lugar só. Perde: campo novo no contrato e mudança no painel.
  - B. O painel continua repetindo a regra, agora com grupos. Perde: regra duplicada.
- **Escolhida**: A (recomendada).
- **Por quê**: A decisão de permissão é da API de domínio.
- **Fonte**: `SH/process/task-handling.ts:54` `export function eligibilityOf(params: ViewedTaskParams): Eligibility {`; `BO/AGENTS.md:51` `Assumir e decidir aparecem também só para quem responde pela tarefa`; `apps/backend/.agents/rules/services-bff.md:29` `pôr a regra de negócio, a validação de domínio, o cálculo e a decisão de permiss...`.

#### D25. Como guardar vários candidatos na tabela do task

- **Questão**: Hoje cada tarefa tem uma chave de responsável no gsi4.
- **Opções**:
  - A. Um item esparso por candidato na mesma tabela e no mesmo gsi4, gravado na mesma transação, com dedupe na leitura da caixa e no máximo 20 referências por tarefa. Ganha: nenhum índice novo, e a caixa já junta várias partições. Perde: transação com mais itens.
  - B. Índice novo. Perde: um índice não guarda vários valores por item.
  - C. Ler a partição do workspace e filtrar. Perde: lê tudo para montar uma caixa.
- **Escolhida**: A (recomendada).
- **Por quê**: Não muda Terraform e reaproveita a junção de partições que existe.
- **Fonte**: `TP/TaskItem.java:78` `item.put("gsi4pk",`; `TP/TaskInbox.java:38` `final class TaskInbox {`; `TF/data/main.tf:177` `{ name = "gsi4", hash_key = "gsi4pk", range_key = "gsi4sk" },`.

#### D26. Número de semântica, catálogo e marcador do workflow

- **Questão**: Os resources e os atributos novos são campos que versão antiga não tem.
- **Opções**:
  - A. Sem número de semântica além do 4 da parte 1; marcador getVersion bpmn-resources no workflow; o catálogo de nós sobe um número. Ganha: segue a D29 da parte 1. Perde: a semântica 4 cresce.
  - B. Número de semântica novo. Perde: número para construção que versão antiga não pode conter.
- **Escolhida**: A (recomendada).
- **Por quê**: O único comportamento que mudaria versão publicada (enviar as instruções) foi deixado fora pela D19.
- **Fonte**: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:357`; `PG/Semantics.java:27` `public static final Semantics CURRENT = new Semantics(THIRD_NUMBER);`; `PG/NodeTypes.java:75` `public static final int VERSION = 5;`; `RW/adapters/in/engine/InterpreterWorkflow.java:1567` `return Workflow.getVersion(ACTIVITIES, Workflow.DEFAULT_VERSION,`.

#### D27. Onde ficam os atributos do Process no documento

- **Questão**: Process.resources é atributo do Process, e não definição. A parte 15 acrescenta outros atributos do Process.
- **Opções**:
  - A. Membro novo process no nível de cima do documento ({resources: []}), que a parte 15 estende. Ganha: separa atributo de definição; as partes 9 e 15 são da mesma sessão. Perde: mais um membro.
  - B. Dentro de declarations. Perde: mistura definição e atributo do Process.
- **Escolhida**: A (recomendada).
- **Por quê**: declarations é o equivalente das Definitions; o que é do Process fica fora dele.
- **Fonte**: `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:145`; `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edge> edges, List<Lane> lanes) {`.

#### D28. Telas

- **Questão**: Onde a pessoa cria e usa cada coisa desta parte.
- **Opções**:
  - A. Aba Recursos no diálogo Definições do editor (criado pela parte 1); seção Responsáveis nas propriedades do bloco; grupos, cargos, unidades e atributos de membro em /administracao/espacos; prioridade, apresentação e reatribuição em /processos/tarefas. Ganha: cada coisa junto de quem usa. Perde: não há visão de recursos entre processos.
  - B. Rota própria de recursos no menu. Só faz sentido com o cadastro do espaço (D05, opção B).
- **Escolhida**: A (recomendada).
- **Por quê**: A administração do espaço e a caixa de tarefas já existem.
- **Fonte**: `BO/src/layout/nav.ts:131` `href: '/administracao/espacos',`; `BO/src/layout/nav.ts:106` `href: '/processos/tarefas',`.

#### D29. Ordem em relação à parte 8 e à parte 1

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O plano diz que a parte 9 depende da 8. Na conferência, só 07:07-139 precisa da parte 8, e a parte 8 precisa desta.
- **Opções**:
  - A. Começar já as fatias 9.1 e 9.2 (sem arquivo da parte 1), fazer 9.3 a 9.8 depois da F1 e só a 9.9 depois da parte 8; a tabela do plano passa a Depende de: 1. Ganha: trabalho em paralelo. Perde: muda a tabela do plano.
  - B. Esperar a parte 8. Perde: a sessão fica parada, com dependência nos dois sentidos.
- **Escolhida**: A (recomendada).
- **Por quê**: A Manual Task distribuída a pessoa ou grupo (07:07-240) e os resources da userTask na sub-classe (01:01-337), da parte 8, usam o ResourceRole desta.
- **Fonte**: `plans/backend/13-catalogo-de-nos-bpmn.md:58` `[Tarefas: serviço, envio`; `plans/backend/13-catalogo-de-nos-bpmn.md:59` `[Recursos e interação humana]`.

#### D30. 07:07-139 e a Manual Task

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O requisito pede os dois tipos de tarefa com envolvimento humano, e a Manual Task é criada pela parte 8.
- **Opções**:
  - A. Manter o requisito nesta parte, numa fatia própria (9.9) depois da parte 8. Ganha: a lista confirmada não muda. Perde: a issue #164 não fecha antes da #163.
  - B. Mover o requisito para a parte 8. Perde: muda as listas e as contagens confirmadas.
- **Escolhida**: A (recomendada).
- **Por quê**: Mover requisito é mudança de escopo.
- **Fonte**: L8081; `tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:396`.

#### D31. Estimativa da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A parte está registrada com 13 pontos; as fatias somam 75.
- **Opções**:
  - A. Registrar a soma das fatias e rever o total da entrega. Ganha: tamanho medido. Perde: muda o total.
  - B. Comprimir as fatias para 13. Perde: número sem base.
- **Escolhida**: A (recomendada).
- **Por quê**: São 72 requisitos em até oito camadas, com um diretório novo no access.
- **Fonte**: `plans/backend/13-catalogo-de-nos-bpmn.md:59` `[Recursos e interação humana]`.

#### D32. Trabalho que encosta em outras partes

- **Questão**: Atributos e tipos desta parte reaparecem nas partes 8, 10, 12, 14 e 15.
- **Opções**:
  - A. Esta parte cria Resource, ResourceRole, implementation e renderings; as outras reusam: userTask na sub-classe (8), responsável por instância (10, pergunta #42), GlobalTask.resources e GlobalUserTask (12, pergunta #45), tipo estruturado e funções de atributo (14), raias e LaneSet de subprocesso (15 e 11, pergunta #5). Ganha: um modelo só.
  - B. Cada parte cria o seu. Perde: duas definições do mesmo elemento.
- **Escolhida**: A (recomendada).
- **Por quê**: As listas repetem requisitos de propósito entre o capítulo 2 e os demais.
- **Fonte**: `plans/backend/13-catalogo-de-nos-bpmn.md:59` `[Recursos e interação humana]`; L7560.

#### D33. Quem registra por que o recurso ficou sem candidato

- **Questão**: A consulta do diretório responde 200 com a lista vazia por motivos diferentes (referência que não existe, grupo sem ninguém, filtro que tirou todos), e a expressão também falha por motivos diferentes. Sem o motivo, quem opera só vê a tarefa parada.
- **Opções**:
  - A. O `access` devolve o motivo de cada pedido na resposta, e o workflow escreve uma linha por pedido sem resultado, com a execução e a etapa. Ganha: uma linha só, com os dois lados. Perde: um campo a mais na resposta da consulta.
  - B. O `access` escreve a linha dele, e o worker, a dele. Ganha: cada serviço se explica sozinho. Perde: duas linhas para o mesmo caso, e a do `access` não sabe qual é a execução.
  - C. Só o status da rota. Perde: o vazio fica igual ao sucesso.
- **Escolhida**: A (recomendada).
- **Por quê**: A rule manda registrar uma vez, onde o caso é tratado, e quem trata é o workflow, que abre a tarefa sem candidato. A recusa devolvida como valor e registrada por quem chama já é o padrão do sinal externo.
- **Fonte**: `.agents/rules/error-handling.md:14` `- **Logue uma vez, onde o erro é tratado**`; `RW/adapters/in/queue/ExternalSignalRequestedRoute.java:56` `if (verdict instanceof ExternalSignalVerdict.Refused(var reason)) {`; D10.

#### D34. Que fato conta a resolução dos recursos

- **Questão**: O desenho manda a linha do tempo registrar a falha da consulta (D10) e a execução mostrar os recursos das atividades sem tarefa (fatia 9.4) e do processo (D16), sem dizer em que fato.
- **Opções**:
  - A. Um fato do `run`, `run.resources-resolved.v1`, gravado quando há expressão, consulta ou recurso sem resultado, na atividade que não abre tarefa e no início da execução (recursos do processo). Leva, por ResourceRole, o id, o papel, o nome do Resource, a quantidade, os ids e, no vazio, o motivo. Ganha: um lugar só na linha do tempo, com o sucesso e a falha. Perde: um registro a mais nessas etapas.
  - B. Campos a mais no `task.dispatched.v1`. Ganha: nenhum fato novo. Perde: não cobre a atividade sem tarefa nem o processo, e o motivo da falha passaria a sair do serviço num contrato.
  - C. Fato só na falha. Perde: quem opera não vê de onde vieram os candidatos.
- **Escolhida**: A (recomendada).
- **Por quê**: A referência simples numa tarefa continua só no despacho, que já está na linha do tempo. O fato novo não sai do serviço, porque não tem esquema em `packages/contracts`.
- **Fonte**: `SH/process/timeline-text.ts:233` `'task.dispatched.v1': (entry) =>`; `OX/Messages.java:32` `return commands.contains(type) || ContractSchemas.exists(type);`; `GUIA:206` `### Fato de domínio novo`.

#### D35. Medida da tarefa sem candidato

- **Questão**: A tarefa sem candidato fica parada até alguém indicar o responsável (D10). A linha de log mostra um caso, mas não diz quantas são nem se aumentam.
- **Opções**:
  - A. Uma medida nova, `UnassignedTasks`, gravada na criação da tarefa: 1 quando ela nasce sem candidato e 0 nas outras, com a propriedade `stepKind`. Ganha: a soma é o total, e a média é a taxa, como no `ConnectorFailures`. Perde: uma linha EMF por tarefa aberta.
  - B. A medida A, mais a duração de cada consulta e a prioridade como propriedade da `HumanWaitTime`. Ganha: mais cortes. Perde: a duração da consulta já sai do trace, por rota, e a prioridade seria um sinal que ninguém pediu.
  - C. Nenhuma medida. Perde: a fila parada só aparece para quem abre a caixa.
- **Escolhida**: A (recomendada).
- **Por quê**: É a única contagem que diz se a atribuição está funcionando, e fica ao lado da medida que o `task` já grava. As propriedades não viram dimensão, então ela não multiplica séries.
- **Fonte**: `TP/DynamoTasks.java:114` `public Uni<HumanTask> create(WorkspaceId workspace,`; `TP/DynamoTasks.java:156` `.invoke(() -> measureWait(change));`; `apps/backend/activity-worker/cmd/activity-worker/connector_metrics.go:29` `WHY: o ConnectorFailures sai com 0 no sucesso e 1 na falha`.

#### D36. Como a operação chega à consulta e às linhas do workflow

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: O cliente REST do worker não repassa o id do pedido, e o serviço chamado gera outro; as linhas do workflow também saem sem ele. A busca pelo `requestId` para no início do workflow (lacunas 5 e 6 do mapa).
- **Opções**:
  - A. O cliente novo do `access` manda o `correlationId` da execução em `X-Request-Id`, e as linhas novas do workflow levam `operação={}` com o mesmo valor. Ganha: a consulta e a linha entram na busca. Perde: o cliente do `process` e as linhas antigas continuam sem ele até a correção da base.
  - B. Fazer como o cliente do `process` e as linhas de hoje, só com o trace e o `run={}`. Ganha: nada novo. Perde: o recurso novo nasce com a lacuna.
  - C. Levar as chaves por um propagador de contexto do SDK do Temporal. Ganha: vale para todas as linhas. Perde: entra no cabeçalho do histórico e pede prova de replay.
- **Escolhida**: A (recomendada).
- **Por quê**: É aditivo, usa um valor que o workflow já tem e não toca as linhas existentes. A forma da linha vale para as outras partes da entrega, e por isso a resposta é do mantenedor.
- **Fonte**: `GUIA:531` `Não há pedido HTTP de entrada de onde repassar o id`; `GUIA:532` `Elas têm as chaves do SDK e o`; `RE/RequestIds.java:30` `.compile("[A-Za-z0-9._-]{1,64}");`.

#### D37. Chaves de correlação nas rotas novas do `access`

- **Questão**: O `access` não põe `workspaceId` nem `operationId` no log, e as rotas dele no BFF usam `{id}`, nome que o log não procura (lacuna 4 do mapa). As rotas do diretório nasceriam sem dizer de que espaço são.
- **Opções**:
  - A. A 9.2 leva ao `access` o filtro que o `task` tem, lendo `id`, o nome do espaço em todas as rotas do serviço (as do diretório também nasceram com `{id}`: relatório de decisões, 24/12 18:22 e 18:46), e escreve as rotas novas do BFF com `{workspaceId}`. Ganha: toda rota do `access` sai com o espaço no log dele. Perde: as rotas antigas do BFF ficam como estão até a correção da base.
  - B. Esperar uma issue só para as lacunas da base. Ganha: um conserto para todos os serviços. Perde: o recurso novo nasce sem o sinal, o que a rule proíbe.
  - C. Trocar `{id}` por `{workspaceId}` em todas as rotas do `access`. Perde: mexe no contrato inteiro do serviço por causa de rotas novas.
- **Escolhida**: A (recomendada).
- **Por quê**: O filtro é uma classe curta, com teste a copiar. O `process` tem a mesma lacuna, mas não ganha rota nesta parte: fica para a correção da base.
- **Fonte**: `GUIA:530` ``Só o `board`, o `run` e o `task` têm o``; `TA/in/rest/RequestCapture.java:30` `LogContext.fill(LogContext.ofRoute(`; `BFF/access_routes.go:19` `"GET /access/workspaces/{id}",`; `.agents/rules/observability-delivery.md:12` `deixar a observabilidade para depois, para outra fatia ou para outra entrega`.

#### D38. Registro de quem mudou o diretório

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: Grupo, cargo, unidade e atributo de membro passam a decidir quem responde por uma tarefa. O `access` não guarda histórico: o único fato dele é a exclusão do espaço, e papéis e membros mudam hoje só com a linha da rota.
- **Opções**:
  - A. Uma linha `INFO` por mudança, com o espaço, o agrupamento, a operação e as quantidades, sem pessoa. Ganha: diz quando e o que mudou, e segue o repositório, que não põe pessoa em log. Perde: não diz quem mudou nem quem entrou ou saiu.
  - B. Fato com autor e histórico na aba Diretório, como o histórico da tarefa. Ganha: responde "quem tirou a Ana do grupo". Perde: item, rota e tela a mais no `access`, cerca de 3 pontos na 9.2, e papéis e membros continuariam sem histórico.
  - C. A linha da opção A com o id da pessoa. Perde: o log passa a guardar pessoa, e a retenção curta não serve de trilha.
- **Escolhida**: A (recomendada).
- **Por quê**: Cobre a investigação com o que já existe. A trilha com autor, se for desejada, vale também para papéis e membros, e cabe numa issue própria.
- **Fonte**: `AA/out/persistence/WorkspaceOutbox.java:33` `static final String DELETED = "workspace.deleted.v1";`; `TP/TaskActivityItem.java:16` `NOTE: um registro do histórico da tarefa, na partição dela, gravado na`; busca por pessoa nas linhas de log dos serviços Java, em 24/12/2026: nenhuma.

#### D39. Painel e alarme das medidas da parte

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A rule pede painel ou alerta como parte do recurso; os ADRs 0011, 0014 e 0051 seguram alarmes e dashboards até haver serviço em produção. Sem painel, a `UnassignedTasks` só se acha por busca no log.
- **Opções**:
  - A. Um dashboard local de medidas de negócio, no Grafana que já existe, lido das linhas EMF e dos `WARN` pelo Loki, sem alarme. Desta parte entram "Tarefas sem candidato" e "Recursos sem resultado, por motivo". Ganha: visão sem ferramenta nova. Perde: a consulta não foi testada, e o Loki guarda 24 h. Custa 1 ponto, uma vez para a entrega inteira.
  - B. Painel e alarme já. Ganha: alguém é avisado. Perde: contraria os três ADRs, que pediriam revisão.
  - C. Nenhum dos dois. Ganha: nada a fazer. Perde: a fila parada depende de alguém procurar.
- **Escolhida**: A (recomendada).
- **Por quê**: Mostra o que a parte cria sem abrir a exceção do alarme. As outras partes da entrega têm a mesma pergunta, e a resposta vale para todas.
- **Fonte**: `docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md:27` `alarmes, dashboards, WAF, CloudFront e deletion protection seguem esperando os gatilhos de lá`; `docs/adr/0051-pilha-local-de-observabilidade.md:12` `o EMF continua sendo a fonte das medidas de negócio`; `OB/config/loki.yaml:55` `retention_period: 24h`.

#### D40. Rendering e parâmetro que a plataforma ignora

- **Questão**: A rendering de tipo desconhecido é guardada e ignorada (D18), e o parâmetro sem atributo mapeado não é usado (D08). Ignorar em silêncio esconde de quem modela que o que ele escreveu não tem efeito.
- **Opções**:
  - A. Aviso da validação, que não impede a publicação, no item do editor; na execução, o parâmetro ignorado aparece pelo nome no fato da resolução (D34). Ganha: quem modela vê antes de publicar. Perde: dois avisos novos, com texto.
  - B. Uma linha de log a cada tarefa aberta. Perde: repete em toda execução o que já se sabia na publicação.
  - C. Nada. Perde: a rule proíbe descartar em silêncio.
- **Escolhida**: A (recomendada).
- **Por quê**: A validação já tem a severidade de aviso, e a tela já a mostra.
- **Fonte**: `PC/domain/model/Severity.java:9` `WARNING("warning");`; `PC/domain/model/ValidationIssue.java:97` `public ValidationIssue warning() {`; `FE/nodes/issue-marker.tsx:34` `const severity = errors > 0 ? 'error' : 'warning';`; `.agents/rules/observability-delivery.md:12` `descartar em silêncio o que o código recusa, ignora ou repete`.

#### D41. Prioridade e apresentação que não se calculam em execução

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A prioridade e os parâmetros da apresentação são expressões. O desenho não diz o que acontece quando uma delas não avalia, ou quando a prioridade sai fora de 0 a 10, numa execução.
- **Opções**:
  - A. A tarefa abre com a prioridade padrão e com o parâmetro em branco no texto, e o workflow escreve uma linha `WARN` com o campo e o motivo. Ganha: o rótulo não para o trabalho. Perde: a tarefa urgente pode abrir como comum.
  - B. Incidente na etapa. Ganha: ninguém trabalha com texto errado. Perde: a execução para por causa de um rótulo.
  - C. Abrir como em A, sem registro. Perde: troca o valor em silêncio, o que a rule proíbe.
- **Escolhida**: A (recomendada).
- **Por quê**: A prioridade que falta já vale 5 (D21), e a falha da atribuição também não abre incidente (D10).
- **Fonte**: D10; D18; D21; `.agents/rules/observability-delivery.md:12` `descartar em silêncio o que o código recusa, ignora ou repete`.

#### D42. Consulta que passa do teto de candidatos

**Precisa da resposta do mantenedor.** A recomendada vale enquanto ele não responder.

- **Questão**: A D25 limita a tarefa a 20 referências, por causa da transação. Uma expressão ou uma consulta pode devolver mais, e o desenho não diz o que acontece.
- **Opções**:
  - A. Gravar as 20 primeiras, em ordem estável pelo id, e registrar o corte numa linha `WARN` e no fato da execução, com quantas vieram e quantas ficaram. Ganha: a tarefa anda, e o corte fica visível. Perde: candidato legítimo fica de fora.
  - B. Tratar como conjunto vazio. Ganha: ninguém recebe por acaso da ordem. Perde: a tarefa para até alguém indicar.
  - C. Gravar os candidatos em mais de uma transação. Ganha: ninguém fica de fora. Perde: a caixa pode mostrar a tarefa pela metade, e a D25 muda.
- **Escolhida**: A (recomendada).
- **Por quê**: Quem distribui vê o corte e reatribui. Grupo, cargo e unidade contam como uma referência só e não chegam ao teto.
- **Fonte**: D25; `TP/TaskItem.java:81` `item.put("gsi4pk",`.

### 3.3 Onde cada pergunta em aberto que toca a parte é respondida

| Pergunta                                                                                       | Resposta                                                                  |
| ---------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- |
| tarefas-lacos-recursos#48: o name de um ResourceRole tem efeito?                               | D04                                                                       |
| tarefas-lacos-recursos#50: HumanPerformer precisa assumir?                                     | D12                                                                       |
| 07-245: que ciclo de vida além de criar, atribuir e concluir?                                  | D20                                                                       |
| 07-265: resourceRef aponta algo além de papel ou pessoa?                                       | D07 (grupo, cargo, unidade, organização) e D14 (não humano)               |
| 07-268: diferença entre Performer, HumanPerformer e PotentialOwner?                            | D12                                                                       |
| 07-270: união e precedência entre vários ResourceRole?                                         | D12                                                                       |
| 07-271: papel do recurso em atividade automática?                                              | D13                                                                       |
| 08-331: recursos do processo são herdados?                                                     | D16; o texto responde que não (L7393), requisito 04:04-143                |
| tarefas-lacos-recursos#42 (parte 10): responsável por instância?                               | parte 10; a expressão da 9.5 é avaliada no escopo de cada instância (D32) |
| subprocessos-chamadas-transacoes#45 (parte 12): implementation e renderings de GlobalUserTask? | D17 e D18 definem os atributos; a tarefa global é da parte 12             |
| subprocessos-chamadas-transacoes#5 (partes 11 e 15): LaneSet próprio muda quem executa?        | partes 11 e 15; raia não atribui tarefa hoje (`PG/RunCompiler.java:114`)  |

## 4. Desenho

Modelos seguidos: as declarações no documento (parte 1), o interpretador puro (ADR 0039), o número de semântica (ADR 0043), a consulta entre serviços por leitura síncrona (ADR 0024) e a arquitetura hexagonal de `apps/backend` (skill `skill-architecture-patterns` e rule `services-java`).

### 4.1 Documento e grafo

```json
{
  "version": 2,
  "declarations": {
    "resources": [
      {
        "id": "res-gerente",
        "name": "Gerente regional",
        "documentation": "",
        "source": { "kind": "role", "id": "<id do papel>" },
        "parameters": [
          {
            "id": "par-regiao",
            "name": "regiao",
            "type": "text",
            "isRequired": false,
            "attribute": "regiao",
            "override": null
          }
        ]
      }
    ]
  },
  "process": {
    "resources": [
      { "id": "rr-dono", "role": "performer", "resourceRef": "res-gerente" }
    ]
  },
  "graph": {
    "nodes": [
      {
        "id": "aprovar",
        "kind": "approval",
        "data": {
          "resources": [
            {
              "id": "rr-1",
              "name": "",
              "role": "potentialOwner",
              "resourceRef": "res-gerente",
              "parameterBindings": [
                {
                  "id": "rpb-1",
                  "parameterRef": "par-regiao",
                  "expression": { "language": "cel", "body": "entrada.regiao" }
                }
              ]
            },
            {
              "id": "rr-2",
              "role": "performer",
              "assignmentExpression": {
                "id": "rae-1",
                "resultType": "person",
                "expression": {
                  "language": "cel",
                  "body": "etapas.pedido.gerente_email"
                }
              }
            }
          ],
          "implementation": "##unspecified",
          "renderings": [
            {
              "id": "ren-1",
              "type": "presentation",
              "language": "pt-BR",
              "name": "Aprovar pedido",
              "subject": "Pedido {$numero}",
              "description": "Confira os itens.",
              "parameters": [
                {
                  "name": "numero",
                  "type": "text",
                  "expression": "entrada.numero"
                }
              ]
            }
          ],
          "priority": "3"
        }
      }
    ]
  }
}
```

- `declarations.resources` entra no registro de declarações da parte 1; `process` é membro novo do nível de cima (D27). Os dois ficam fora do hash canônico quando vazios, como as declarações, para o hash das versões publicadas não mudar.
- `source.kind`: `role`, `group`, `position`, `unit`, `person`, `card-assignee`, `workspace` (organização) ou `none` (recurso não humano). `role` do ResourceRole: `resourceRole`, `performer`, `humanPerformer` ou `potentialOwner`.
- `ResourceRole`, `ResourceParameterBinding`, `ResourceAssignmentExpression`, `Resource`, `ResourceParameter` e `Rendering` têm `id` (são BaseElement), único no processo.
- O tipo do parâmetro é o id de um `ItemDefinition` das declarações ou um tipo simples (`text`, `number`, `date`, `boolean`), a mesma regra que a parte 1 usa para a CorrelationProperty.
- O leitor do documento (`PD/DocumentValues.java:194`) passa a ler e escrever os membros novos, com recusa por caminho, sem deixar de ler `assignee` (D15).

### 4.2 Catálogo de nós

| Campo            | Onde                                                                                                          | Tipo                              |
| ---------------- | ------------------------------------------------------------------------------------------------------------- | --------------------------------- |
| `resources`      | toda atividade, pelo helper `activity()` (`PG/NodeTypes.java:294`), inclusive os tipos novos das partes 1 e 8 | lista de ResourceRole             |
| `implementation` | Tarefa humana e Aprovação (e a userTask da parte 8)                                                           | texto, padrão `##unspecified`     |
| `renderings`     | Tarefa humana e Aprovação                                                                                     | lista de Rendering                |
| `priority`       | Tarefa humana e Aprovação                                                                                     | expressão CEL que devolve inteiro |

`assignee` continua no catálogo para ler documentos gravados, e o editor deixa de oferecê-lo. A versão do catálogo sobe um número a partir da que a F1 deixar (`PG/NodeTypes.java:75` `public static final int VERSION = 5;`).

### 4.3 Validação e publicação (`process`)

Classes novas ao lado das regras atuais de `PC/domain/model`, compostas pelo `GraphValidator`: `ResourceRules` e `RenderingRules`. Códigos novos, com texto em PT-BR, como em `PC/domain/model/FieldRules.java:105`:

- ids repetidos; `resourceRef` que não existe; `resourceRef` junto de `assignmentExpression` (D03); binding sem `resourceRef`; `parameterRef` que não existe; parâmetro obrigatório sem binding; nome de parâmetro repetido; tipo desconhecido;
- papel humano (humanPerformer, potentialOwner) apontando recurso sem origem (D14);
- expressão que não compila, conferida pela porta `ExpressionEngine` (`PGP/ExpressionEngine.java:25`), e `resultType` fora da lista;
- `implementation` que a publicação não aceita (D17);
- dois renderings do mesmo tipo e idioma; `{$parametro}` sem declaração, com `{{` e `}}` como chaves literais, como no WS-HumanTask (WSHT 1.1 L1901);
- prioridade literal fora de 0 a 10;
- `assignee` e `resources` no mesmo bloco (D15).

A existência do papel ou do grupo não é conferida na publicação, como hoje (`PG/Assignee.java:15`); em execução, o que não existe vale conjunto vazio. A simulação mostra, por etapa, quem seria atribuído (papel, grupo, consulta e parâmetros calculados), sem consultar o diretório.

### 4.4 Interpretador puro

- Ao abrir uma atividade, o interpretador monta os pedidos de recurso: para cada ResourceRole, a origem do Resource com os parâmetros calculados dos bindings, ou o resultado da expressão com o `resultType`. Os pedidos vão em `RunOpenStep` (`PG/RunOpenStep.java:25`), ao lado de `assignee`.
- Expressão que não avalia marca o pedido como falho, que vale conjunto vazio (D10). O interpretador não faz I/O, como manda o ADR 0039.
- Para a apresentação, calcula os `presentationParameters` e a prioridade.
- Raiz nova de expressão `atividades.<chave>` com `actualOwner`, `taskPriority` e `state` (D22). As chaves de `etapas` não mudam (`PG/DataKeys.java:24`).
- Recursos do Process: avaliados no início, guardados no estado da execução (D16). Nenhuma atividade os lê.
- Nada de relógio nem de id aleatório dentro da lib.

### 4.5 Worker

- Atividade nova `ResolveResources` (em `adapters/in/engine`), com um `AccessClient` em `adapters/out/rest` no molde do `ProcessClient` (`RW/adapters/out/rest/ProcessClient.java:20`): `POST /v1/workspaces/{workspaceId}/directory/resolutions`, que é consulta (sem efeito), com o token de máquina do `run`.
- Prazo por chamada e tentativas limitadas com espera crescente; esgotadas, o pedido vale vazio e a linha do tempo registra a falha, sem e-mail nem atributo no log.
- Só consulta o diretório quando há parâmetro ou expressão; referência simples a papel, grupo, cargo ou unidade segue no despacho como está.
- Marcador `Workflow.getVersion` `bpmn-resources`, no padrão de `RW/adapters/in/engine/InterpreterWorkflow.java:1567`, e história de replay em `apps/backend/run/worker/src/test/resources/histories/`.
- A projeção (`RW/adapters/in/engine/EffectViews.java:56`) passa a levar `candidates`, `reserveFor`, `priority`, `presentation` e `implementation`, cada um só quando existe (`RW/adapters/in/engine/EffectViews.java:237`).
- A reatribuição por intervenção aceita os tipos novos (`RA/in/rest/ResolutionAssignee.java:20`).

### 4.6 Serviços e donos

| Serviço                                   | É dono de                                                                     | Mudança                                                                      | Portas e adaptadores                                                                                                          |
| ----------------------------------------- | ----------------------------------------------------------------------------- | ---------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- |
| `access`                                  | diretório do espaço (grupo, cargo, unidade, atributos de membro) e a consulta | agregado, casos de uso, rotas e consulta de resolução                        | porta de repositório no núcleo; adaptador DynamoDB na tabela do `access`; recurso REST                                        |
| `process`                                 | definição e validação                                                         | `ResourceRules`, `RenderingRules`, simulação e catálogo                      | núcleo puro; sem consulta nova                                                                                                |
| `run`                                     | recursos da instância do processo e da atividade                              | atividade de consulta, registro na execução, reatribuição                    | porta `ResourceDirectory` no núcleo, adaptador REST para o `access`                                                           |
| `task`                                    | candidatos, dono efetivo, prioridade, apresentação e state da tarefa          | candidatos e vazio, reserva do dono único, `eligible`, rota de prioridade    | a porta `People` passa a devolver grupos e atributos (`TA/out/rest/AccessPeople.java:60`, `TA/out/rest/AccessClient.java:44`) |
| `backoffice-bff`                          | nada                                                                          | padrões novos no repasse (`BFF/access_routes.go:7`, `BFF/task_routes.go:12`) | sem regra de negócio                                                                                                          |
| `board`, `integration`, `activity-worker` | nada                                                                          | nada                                                                         |                                                                                                                               |

Entre serviços, a única chamada síncrona nova é a leitura `run` para `access`, sem efeito e sem ciclo (`apps/backend/AGENTS.md:32` `Serviço pode consultar serviço; operação entre eles, só por mensagem`). O que muda estado continua por comando e evento.

### 4.7 Contratos e infraestrutura

- `CT/schemas/task.dispatched.v1.json`: campos opcionais `candidates` (lista de kind e id), `reserveFor`, `priority`, `presentation` e `implementation`. Campo opcional novo é compatível (`docs/adr/0031-contratos-entre-linguagens.md:16` `Compatível: acrescentar campo opcional na mesma versão.`). **Atenção:** um consumidor antigo ignoraria `candidates: []` e abriria a tarefa para qualquer membro. Produtor e consumidor mudam na mesma entrega, sem versões misturadas (hoje só há o Floci), pela regra do `docs/adr/0031-contratos-entre-linguagens.md:18`; se isso não puder valer, o contrato vira `v2`.
- OpenAPI: `access` (diretório, atributos, consulta), `task` (candidatos, `eligible`, prioridade, apresentação, state), `run` (recursos na execução, tipos da reatribuição), `process` (códigos de validação e simulação).
- Terraform: escopo `process-platform-services/directory.read` no resource server e no client do `run` (`TF/platform/identity.tf`) e `ACCESS_BASE_URL` = `access/api/base-url` no serviço do worker (`TF/services/services.auto.tfvars`). Dono único: tudo do Terraform, como hoje. Nenhuma tabela nem índice novo (`TF/data/main.tf:165`).
- O `access` passa a aceitar o token de máquina do `run` só na rota de consulta, como o `process` faz nas leituras dele (`docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md:18`).

### 4.8 Semântica e versões publicadas

- Nenhum número de semântica além do 4 da parte 1 (`PG/Semantics.java:27`): os resources e atributos são campos que versão antiga não tem (D26).
- Versão publicada continua igual: o documento é imutável, `assignee` segue sendo lido e interpretado como hoje, o hash canônico não muda e os campos novos do despacho não aparecem.
- Execuções em andamento: a consulta entra atrás do `getVersion`, e as histórias gravadas continuam passando no replay.

### 4.9 ADRs

- ADR novo (o próximo número livre; 0058 se a parte 1 usar o 0057): recursos, papéis de pessoas, diretório do espaço, consulta em execução e atributos da User Task.
- Revisão no PR da fatia que muda o que dizem: 0021 (o diretório é do `access`, e não do provedor), 0031 e 0040 (campos do `task.dispatched.v1`), 0033 (leitura do `access` pelo client de máquina do `run`), 0039 (forma canônica com `process` e `resources`), 0043 (tipos da reatribuição).

### 4.10 Telas

| Tela                                                                    | Rota e menu                                                                    | Permissão                                                                                        | Carregando                 | Vazio                                                              | Erro                                                       |
| ----------------------------------------------------------------------- | ------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------ | -------------------------- | ------------------------------------------------------------------ | ---------------------------------------------------------- |
| Diretório: grupos, cargos, unidades (criar, ver, alterar, remover)      | `/administracao/espacos` (`BO/src/layout/nav.ts:131`), aba Diretório do espaço | `workspace:manage` para alterar; membros do espaço veem                                          | junto da leitura do espaço | "Nenhum grupo, cargo ou unidade" com a ação de criar               | `ErrorState`; nome repetido no campo                       |
| Atributos do membro                                                     | mesma, linha do membro                                                         | `workspace:manage`                                                                               | o da tela atual            | sem atributo, a linha mostra só os papéis                          | texto do código recusado                                   |
| Caixa: candidatos, prioridade, state, apresentação, reatribuir a vários | `/processos/tarefas` (`BO/src/layout/nav.ts:106`)                              | `tasks:read` para ver, `tasks:complete` para assumir, `tasks:assign` para reatribuir e priorizar | o da caixa                 | "Nenhuma tarefa"; tarefa sem candidato marcada para quem distribui | texto do `task` por código                                 |
| Definições, aba Recursos                                                | editor, botão Definições da parte 1                                            | `processes:read` e `processes:update`                                                            | junto do processo          | "Nenhum recurso definido" com a ação de criar                      | marca de problema no item; remover recurso em uso diz onde |
| Propriedades do bloco, seção Responsáveis                               | editor                                                                         | `processes:update`                                                                               | papéis e grupos do espaço  | "Qualquer membro com a permissão"                                  | referência a item que sumiu aparece como hoje              |
| Recursos do processo                                                    | editor, coluna da esquerda                                                     | `processes:update`                                                                               | junto do processo          | "Sem responsável pelo processo"                                    | marca de problema                                          |
| Execução: recursos da etapa e do processo, falha de consulta            | `/processos/execucao`                                                          | `executions:read`                                                                                | o da tela atual            | sem recurso, a seção não aparece                                   | texto da falha da consulta                                 |

Caixa de marcação usa o `CheckField`, texto em PT-BR com rótulos acessíveis, e o e2e simula o BFF no navegador, conferido contra o OpenAPI do serviço dono.

### 4.11 Observabilidade

Acrescentada em 24/12/2026, depois da cobrança do mantenedor. A régua é o checklist do mapa (`GUIA:150` `## Checklist por tipo de mudança`) e a rule `observability-delivery`. As citações desta seção e dos itens de observabilidade das fatias são da branch `feat/GH-224-task-instance-attributes` em 24/12/2026, e não da `main`. Nada foi visto rodando (seção 7).

Quem opera precisa ver, sem abrir o código: quem ficou responsável por cada etapa e por qual regra; a tarefa que nasceu sem candidato, com o motivo; o que a plataforma ignorou ou cortou; e quando o diretório mudou.

**Painel e BFF**

- **Vem sozinho:** o registro começa no BFF, com uma linha por pedido (`BFF/router.go:78` `slog.Log(r.Context(), level, "request_completed", append(summary, correlationOf(r)...)...)`), o trace e o `X-Request-Id` na resposta (`BFF/runtime.go:164` `w.Header().Set(requestIDHeader, id)`). Do navegador não sai sinal nenhum (`GUIA:342` `Do navegador não sai sinal nenhum.`).
- **A escrever:** as rotas novas com `{workspaceId}`, o nome que o log procura (`BFF/router.go:87` `var correlationPathValues = []string{"workspaceId", "cardId", "runId"}`).
- **A escrever:** o texto de cada fato novo na linha do tempo (`SH/process/timeline-text.ts:231` `const TEXTS: Readonly<Record<string, EntryText>> = {`) e no histórico da tarefa (`SH/process/task-activity-text.ts:12` `const TEXT_BY_TYPE: Readonly<Record<string, string>> = {`). Sem ele, a tela mostra o nome do tipo ou "Registro da tarefa".
- **A escrever:** o texto de cada `code` novo, e o de `not_eligible`, que hoje só fala em pessoa e papel (`SH/api/task-errors.ts:37` `'Esta tarefa é de outra pessoa ou de um papel que você não tem neste espaço.',`).
- A rota da consulta do diretório é de máquina e não entra na lista do BFF.

**`access`**

- **Vem sozinho:** a linha da rota, o `requestId`, o erro inesperado uma vez, o trace e as medidas por rota (`GUIA:178` `Volume, 4xx, 5xx e p95 da rota nos dashboards.`). O volume, o erro e a demora da consulta do diretório saem daí, sem medida nova.
- **A escrever:** o filtro das chaves de correlação (D37), a linha da mudança do diretório (D38) e o motivo do vazio na resposta da consulta (D33).
- O `access` não grava medida de negócio, então não precisa do bloco EMF.

**`process`**

- **Vem sozinho:** a linha, o trace e as medidas das rotas de rascunho, validação, simulação e publicação. A publicação recusada sai como `422` (`PA/in/rest/ErrorMapper.java:64` `case INVALID_GRAPH, INVALID_DESTINATION -> UNPROCESSABLE;`), sem dizer no log qual regra recusou (`GUIA:538` ``O `code` da recusa não está em log nem em medida``).
- **A escrever:** os avisos da validação para o que será ignorado (D40). Nenhuma linha de log.

**Interpretador puro**

- **Vem sozinho:** nada. Núcleo não tem logger (`GUIA:194` `Nenhum núcleo tem logger, e a regra é não importar OpenTelemetry`).
- **A escrever:** o resultado como valor. Cada pedido de recurso volta com o id do ResourceRole, o nome do Resource e, quando não há resultado, o motivo. O mesmo vale para a prioridade e os parâmetros da apresentação (D41).

**`run-worker`**

- **Vem sozinho:** os spans `StartActivity:` e `RunActivity:` da `ResolveResources`, no trace do início da execução (`RWT/adapters/in/engine/WorkflowTracingReplayTest.java:212` `assertTrue(names.stream().anyMatch(n -> n.startsWith("RunActivity:")),`), e um `WARN` do SDK por tentativa que falha (`GUIA:271` ``A falha de uma atividade Java, em `WARN`, a cada tentativa.``).
- **A escrever:** a linha do pedido sem resultado, depois de esgotadas as tentativas, pelo logger do workflow, que cala no replay (`RW/adapters/in/engine/InterpreterWorkflow.java:265` `private final Logger log = Workflow.getLogger(InterpreterWorkflow.class);`).
- **A escrever:** a chamada ao `access` dentro do `CallerTrace`, para o span não sair sem pai (`RW/adapters/out/rest/CallerTrace.java:12` `/** Mantém o trace de quem chama num cliente REST que busca token. */`), e com o id da operação (D36).
- **A escrever:** a história `resources` nas duas listas de replay, a comum e a dos traces. Esquecer a segunda não quebra teste nenhum (`GUIA:283` `São listas separadas, e esquecer a segunda não quebra teste nenhum.`).
- Nenhum span dentro do workflow (`apps/backend/run/AGENTS.md:7` `nada novo nele pode abrir um`).

**`run`**

- **Vem sozinho:** do fato em diante, a linha do tempo, a outbox e o registro de mudanças, na mesma transação (`RP/CommandRecords.java:126` `TimelineItem.of(workspace, written.run(), facts.get(position),`).
- **A escrever:** o fato `run.resources-resolved.v1` (D34), com cada elo entre o workflow e ele (`GUIA:299` `Quem o emite no workflow`).

**Mensagem `task.dispatched.v1`**

- **Vem sozinho:** o `traceparent` no envelope, a publicação, a repetição pela varredura e os spans `publish` e `process` com o nome do tipo, porque ele tem esquema (`OX/MessageSpan.java:75` `return ContractSchemas.exists(type) ? type : UNKNOWN_TYPE;`). O destino no barramento não muda.
- **A escrever:** os exemplos do contrato com os campos novos, um deles com `candidates` vazio.

**`task-consumer` e `task`**

- **Vem sozinho:** as chaves, o span e a idade da mensagem (`TQ/adapters/in/queue/CommandsHandler.java:146` `MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),`); a falha, uma vez; o histórico de cada fato da tarefa (`TP/TaskActivityItem.java:42` `item.put(TYPE, TaskTable.text(fact.type()));`); e a espera humana, da abertura à decisão (`TP/DynamoTasks.java:169` `MetricLines.HUMAN_WAIT_TIME,`).
- **A escrever:** a medida `UnassignedTasks` (D35), e nos fatos da tarefa o que muda: quantos candidatos ela tem e se nasceu reservada.
- A caixa de quem está em muitos grupos lê uma partição por grupo (`TP/DynamoTasks.java:51` `static final int PARTITION_READS = 4;`). O DynamoDB não aparece no trace; a demora se vê no p95 da rota da caixa.

**Infraestrutura**

- **Vem sozinho:** o log do `run-worker` (`OB/variables.tf:129` `run_worker      = "/ecs/run-worker"`) e o das Lambdas pelo prefixo (`OB/variables.tf:127` `lambda          = "/aws/lambda/"`). Não há função, fila nem tabela nova.
- **A escrever:** nada no Collector, porque nenhum atributo novo vai no span (`OB/config/collector.yaml:58` `allow_all_keys: false`).

Linhas de log novas:

| Linha                                 | Nível                                                                                                  | Campos                                                                        | Onde                                             | Fatia                              |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------- | ------------------------------------------------ | ---------------------------------- |
| "Recurso sem resultado"               | `WARN` quando a resolução falhou ou a tarefa ficou sem candidato; `INFO` no vazio que não para ninguém | `run`, `etapa`, `ficha`, `recurso`, `motivo`, `candidatos` e `operação` (D36) | `RW/adapters/in/engine/InterpreterWorkflow.java` | 9.4; motivos novos na 9.5 e na 9.6 |
| "Candidatos cortados no teto"         | `WARN`                                                                                                 | os da linha acima, com `recebidos` e `gravados` (D42)                         | a mesma classe                                   | 9.5                                |
| "Apresentação incompleta"             | `WARN`                                                                                                 | `run`, `etapa`, `ficha`, `campo`, `motivo` e `operação` (D41)                 | a mesma classe                                   | 9.8                                |
| `directory_group_changed`             | `INFO`                                                                                                 | `groupId`, `kind`, `change` e `members`; o espaço e a operação vêm do `mdc`   | `AA/in/rest/WorkspaceGroupsResource.java` (novo) | 9.2                                |
| `directory_member_attributes_changed` | `INFO`                                                                                                 | `attributes`, só com as chaves; o espaço e a operação vêm do `mdc`            | `AA/in/rest/WorkspaceMembersResource.java`       | 9.2                                |

Motivos da linha "Recurso sem resultado" e do fato da resolução:

| Motivo                  | Quando                                                            | Quem descobre | Fatia |
| ----------------------- | ----------------------------------------------------------------- | ------------- | ----- |
| `card_without_assignee` | a origem é o responsável do cartão, e o cartão não tem (D10, D15) | worker        | 9.4   |
| `expression_failed`     | a expressão não avaliou                                           | interpretador | 9.5   |
| `invalid_result`        | a expressão devolveu o que não é pessoa nem agrupamento           | interpretador | 9.5   |
| `query_failed`          | o `access` não respondeu, e as tentativas acabaram                | worker        | 9.5   |
| `unknown_reference`     | a pessoa, o papel ou o agrupamento não existe no espaço           | `access`      | 9.5   |
| `no_member`             | o papel ou o agrupamento existe e está sem ninguém                | `access`      | 9.5   |
| `filtered_out`          | havia membros, e os parâmetros tiraram todos                      | `access`      | 9.6   |

- Falhou quer dizer `expression_failed`, `invalid_result`, `query_failed` ou `unknown_reference`; os outros motivos são vazio. É a separação de níveis do mapa: recusa e dependência fora em `WARN`, o que não muda nada em `INFO` (`GUIA:83` `O resultado de uma unidade de trabalho e o que não mudou nada`).
- Nome e e-mail de pessoa, e valor de atributo ou de parâmetro, não vão para log, fato nem mensagem de erro. Vai a chave do atributo, que é do desenho.
- Os códigos são só minúsculas e sublinhado. O `state` da D23 (`Active`, `Completed`) tem maiúscula: numa linha com a chave `state=`, o Collector o corta (`GUIA:48` `só passa com minúsculas e sublinhado`). Nenhuma linha nova o usa.

**Traces.** O caminho de uma etapa com consulta aparece inteiro, sem span escrito à mão: a atividade `ResolveResources`, a chamada ao `access` e a rota dele ficam no trace do início da execução; a publicação e o consumo do `task.dispatched.v1` são traces próprios, ligados por link (`OX/MessageSpan.java:87` `origin.flatMap(TraceParent::spanContextOf).ifPresent(builder::addLink);`). O link depende de o `traceparent` entrar no item que a atividade grava, o que nenhum teste confere hoje (`GUIA:552` ``O `traceparent` no item que uma **atividade** do workflow grava.``).

**Painéis e alertas.** As rotas novas aparecem sozinhas nos dashboards **Serviços** e **Serviço**, sem mudar arquivo. Medida de negócio não tem painel, e não há alarme na plataforma. Se o mantenedor aprovar a opção A da D39, entram o arquivo `OB/config/grafana-dashboard-business.json` (novo), a montagem dele em `OB/main.tf`, ao lado dos outros (`OB/main.tf:219` `LOGS_DASHBOARD                        = file("${path.module}/config/grafana-dashboard-logs.json")`), e a linha no `OB/README.md`. Consultas, não testadas:

```logql
sum(sum_over_time({service_name="task-consumer"} |= "UnassignedTasks" | json | unwrap UnassignedTasks [1h]))
{service_name="run-worker"} |= "Recurso sem resultado"
```

Como quem opera vê cada elemento:

| Elemento                                            | Funcionou                                     | Recusado ou ignorado                                 | Falhou                                                                                |
| --------------------------------------------------- | --------------------------------------------- | ---------------------------------------------------- | ------------------------------------------------------------------------------------- |
| Diretório: grupo, cargo, unidade e atributo (9.2)   | aba Diretório e linha `directory_*`           | texto do código na tela; status na linha da rota     | `5xx` da rota no dashboard **Serviço**                                                |
| Vários candidatos numa tarefa (9.2)                 | caixa de cada um e histórico da tarefa        | `not_eligible`, com o texto novo                     | `access` fora: `500` da rota do `task`, com a causa no log                            |
| Resource e ResourceParameter (9.3)                  | aba Recursos e versão publicada               | problema ou aviso no item; `422` na publicação       | erro da rota do `process`                                                             |
| Performer, HumanPerformer e PotentialOwner (9.4)    | candidatos na tarefa e na linha do tempo      | problema no bloco                                    | tarefa marcada para quem distribui, linha "Recurso sem resultado" e `UnassignedTasks` |
| Dono potencial único (9.4)                          | histórico: a tarefa abriu reservada           | não se aplica                                        | não se aplica                                                                         |
| Recurso não humano ou de atividade automática (9.4) | fato da resolução na linha do tempo           | problema no bloco                                    | o fato traz o motivo; a etapa segue                                                   |
| ResourceAssignmentExpression (9.5)                  | fato da resolução, com a quantidade           | problema na expressão, ao validar                    | motivo no fato e na linha                                                             |
| Consulta e ResourceParameterBinding (9.6)           | fato, com os parâmetros usados pelo nome      | parâmetro ignorado ou sobreposto, no aviso e no fato | `query_failed` ou `filtered_out`; tentativas em `WARN`; rota do `access` no dashboard |
| Recursos do Process (9.7)                           | fato no início da execução e tela da execução | problema no processo                                 | motivo no fato; a execução segue                                                      |
| implementation (9.8)                                | valor na tarefa                               | erro da validação, com o motivo                      | não se aplica                                                                         |
| Rendering (9.8)                                     | texto da apresentação na tela da decisão      | aviso no editor (D40)                                | linha "Apresentação incompleta"                                                       |
| taskPriority (9.1 e 9.8)                            | selo na caixa e histórico da tarefa           | texto do código na tela                              | linha "Apresentação incompleta" (D41)                                                 |
| actualOwner e state (9.1 e 9.5)                     | tela da tarefa; os fatos de assumir e decidir | não se aplica                                        | expressão que não avalia: o caminho das outras expressões                             |
| Manual Task (9.9)                                   | o mesmo da 9.4                                | o mesmo da 9.4                                       | o mesmo da 9.4                                                                        |

Limites que a parte herda da base:

- A referência simples a papel, grupo, cargo ou unidade não é conferida na abertura (seção 4.5). Se ela sumiu ou está sem ninguém, a tarefa nasce com um candidato, mas ninguém pode assumi-la. A `UnassignedTasks` não conta esse caso: ele só aparece na tela de quem distribui e na espera da tarefa.
- A recusa de regra não diz o `code` no log, e o log não diz de qual tarefa é o pedido (lacunas 12 e 18 do mapa). A correção é da base, para todos os serviços.
- As linhas do `process` saem sem o espaço (lacuna 4 do mapa, D37).

**Estimativas.** Nenhuma muda. O que a observabilidade acrescenta fica abaixo de 1 ponto em cada fatia, pela régua da própria parte (na 9.5, 1 ponto é "validação de expressão e resultType"): na 9.2, um filtro copiado, duas linhas de log e textos; na 9.4, uma medida, uma linha e o corpo do fato que a fatia já precisava gravar para mostrar os recursos na execução; na 9.5, os motivos, o cabeçalho e as listas de replay; na 9.6 e na 9.7, campos e textos do mesmo fato; na 9.8, uma linha e um aviso. Somado, é da ordem de 2 a 3 pontos espalhados, dentro do arredondamento da escala (2, 5, 8, 13). O total continua 75. A opção A da D39 soma 1 ponto, uma vez para a entrega inteira, e a B da D38 soma cerca de 3 à 9.2; nenhuma das duas está na conta.

## 5. Fatias

Cada fatia é sub-issue da #164, na milestone da entrega, aberta pelo `issue-create.mjs`, e cabe num PR. A ordem põe primeiro o que não toca os arquivos do primeiro pacote da parte 1. Todo requisito está numa única fatia (conferido por script). Os casos de conformidade ficam em `PGT/conformance/`; o registro `ConformanceCases.java` também é editado pela parte 1, e o conflito é de uma linha por classe de casos.

### 5.1 Dependência do plano: o que precisa da parte 8 e da parte 1

O plano registra que a parte 9 depende da 8, e a 8, da 1 (`plans/backend/13-catalogo-de-nos-bpmn.md:58` `[Tarefas: serviço, envio`; `plans/backend/13-catalogo-de-nos-bpmn.md:59` `[Recursos e interação humana]`). Conferido requisito a requisito:

| O quê                                                                            | Precisa de          | Por quê                                                                                                                                          |
| -------------------------------------------------------------------------------- | ------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ |
| 07:07-139 (fatia 9.9)                                                            | parte 8             | a Manual Task não existe na `main`; é a 8 que a cria                                                                                             |
| Fatias 9.3 a 9.8                                                                 | F1 da parte 1       | declarações no documento, `ItemDefinition`, diálogo Definições, catálogo 6 e semântica 4 (`tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:598`) |
| Fatias 9.1 e 9.2                                                                 | nada de outra parte | mexem em `task`, `access`, BFF e telas fora do editor                                                                                            |
| `receive-task` e os tipos da parte 8 com `resources`                             | nada a fazer depois | o campo entra no helper de atividade, e os tipos novos o herdam                                                                                  |
| Parte 8: 07:07-240 (Manual Task distribuída) e 01:01-337 (resources da userTask) | esta parte          | usam o ResourceRole e o diretório daqui                                                                                                          |

Logo, a parte 9 não precisa esperar a parte 8 (D29). A parte 15 (desta sessão) depende daqui para as raias apontarem um Resource e para o membro `process`.

### 9.1. Atributos de instância e ciclo de vida da tarefa no task

- **Objetivo:** A tarefa passa a ter prioridade (padrão 5, alterável por quem tem tasks:assign), state do ciclo de vida e o dono efetivo com o nome do atributo, visíveis em Minhas tarefas. Os requisitos já atendidos da User Task são provados de novo sobre o contrato novo.
- **Depende de:** nada.
- **Estimativa:** 5. Conta: task: prioridade, state e actualOwner no domínio, na persistência, no contrato e na rota de alterar prioridade (3); tela de tarefas, BFF e e2e (2).
- **Toca arquivos da parte 1:** não: nenhum.
- **Projetos:** task, task-core, task-persistence, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos (4):** 07:07-123, 07:07-140, 07:07-145, 07:07-146.
- **Prepara:** 07:07-152, 07:07-153 (fecham na 9.5) e 07:07-154 (fecha na 9.8).
- **Ordem dentro da fatia:** Domínio e persistência; contrato e rota; BFF; tela; e2e.
- **Arquivos por camada:**
  - task: TC/domain/model/HumanTask.java, TC/application/service/ChangeTaskPriority.java (novo), TA/in/rest/TaskResponse.java e o recurso da rota nova, TP/TaskItem.java, apps/backend/task/openapi/openapi.yaml.
  - BFF: BFF/task_routes.go.
  - Painel: FE/tarefas/task-table.tsx e use-inbox-actions.ts; SH/api/task-api.ts.
  - E2E: E2E/process-tasks.spec.ts e E2E/support/.
- **Prova por requisito:**
  - 07:07-123: e2e process-tasks: tarefa aberta, listada e concluída.
  - 07:07-140: caso 07:07-140 (existe) e e2e process-tasks.
  - 07:07-145: testes do task-core: abrir, assumir e decidir.
  - 07:07-146: testes do ciclo de vida e do state no task-core.
- **Observabilidade:** o que a fatia tem de ter, pelo mapa (o código dela é auditado à parte).
  - **Vem sozinho:** a rota de alterar a prioridade traz a linha `request_completed`, o `requestId`, o trace e as medidas por rota; o espaço e a operação entram pelo filtro do `task` (`TA/in/rest/RequestCapture.java:30` `LogContext.fill(LogContext.ofRoute(`).
  - **Fato:** a mudança de prioridade é um fato da tarefa, com a prioridade nova, gravado na outbox, no registro de mudanças e no histórico dela; a prioridade que uma tarefa migrada herda vai no fato da herança. O pedido que não muda nada fica só na linha da rota, como nos outros comandos do `task` (`TC/application/service/TaskWrites.java:35` `/** Grava a mudança; sem fatos, devolve a tarefa como está. */`).
  - **Log e medida:** nada novo. O fato já é o registro durável (`GUIA:224` `O fato já é o registro durável`), e a troca não fecha um intervalo (D35). `state` e `actualOwner` saem do estado e de quem assumiu, que já têm fatos.
  - **Trace:** o span da rota, no BFF e no `task`, sem atributo novo.
  - **Tela:** o texto de cada fato no histórico, com a prioridade, e o de cada `code` que a rota devolve.
  - **Arquivos:** TC/domain/model/TaskFact.java, TP/EventBodies.java, BFF/task_routes.go (rota com `{workspaceId}`), SH/process/task-activity-text.ts e SH/api/task-errors.ts.
  - **Prova:** o histórico e a outbox de cada fato em `TPT/TaskHistoryRecordsTest.java:80` `void writesTheHistoryOfEachFactWithTheEventOfTheOutbox(TaskFact fact) {`; o corpo em TPT/EventBodiesTest.java; o texto em SH/process/task-activity-text.spec.ts.
  - **Conferência local:** alterar a prioridade pela tela, colar o `X-Request-Id` no dashboard **Logs** e ver o BFF e o `task`; ver a rota no dashboard **Serviço** e o fato no histórico da tarefa.

### 9.2. Diretório do espaço e vários donos potenciais na tarefa

- **Objetivo:** A pessoa cadastra grupos, cargos, unidades e atributos de membro; quem distribui indica para uma tarefa um ou vários candidatos (pessoa, papel, grupo, cargo, unidade); qualquer candidato assume.
- **Depende de:** D07 e D08 decididas.
- **Estimativa:** 13. Conta: access: agrupamentos (grupo, cargo, unidade) e atributos de membro no domínio, na persistência e na API (5); telas do diretório e BFF (3); task: candidatos, elegibilidade no servidor, chaves da caixa e reatribuição (3); tela de tarefas e e2e (2).
- **Toca arquivos da parte 1:** não: nenhum (o seletor de responsável em FE/properties/ só muda na 9.4, que o substitui).
- **Projetos:** access, access-core, task, task-core, task-consumer, task-persistence, backoffice-bff, backoffice, backoffice-e2e.
- **Requisitos (2):** 07:07-163, 07:07-239.
- **Prepara:** 07:07-060 e 07:07-162 (fecham na 9.4).
- **Ordem dentro da fatia:** access (domínio, persistência, API e tela); task (porta People, candidatos, persistência); reatribuição na tela; e2e.
- **Arquivos por camada:**
  - access: AC/domain/model/DirectoryGroup.java (novo) e Membership.java; AC/domain/port/out/ (repositório); AC/application/service/CreateGroup.java, UpdateGroup.java, DeleteGroup.java (novos) e AssignMember.java; AA/in/rest/WorkspaceGroupsResource.java (novo), WorkspaceMembersResource.java, MemberRequest.java, MemberResponse.java e WorkspaceDetailsResponse.java; AA/out/persistence/ (item de grupo); apps/backend/access/openapi/openapi.yaml.
  - task: TC/domain/model/TaskAssignee.java, HumanTask.java, WorkspaceMember.java e Caller.java; TC/application/service/ListMyTasks.java e AssignTask.java; TA/out/rest/AccessClient.java e AccessPeople.java; TA/in/rest/AssignmentRequest.java e TaskResponse.java; TP/TaskItem.java, TaskInbox.java e DynamoTasks.java; openapi do task.
  - BFF: BFF/access_routes.go.
  - Painel: administracao/espacos (aba Diretório e atributos do membro), FE/tarefas/, SH/process/task-handling.ts e workspace-directory.tsx.
  - E2E: E2E/access-directory.spec.ts (novo) e E2E/process-task-assignment.spec.ts.
- **Prova por requisito:**
  - 07:07-163: teste do task-core: candidato de grupo assume; e2e de assumir.
  - 07:07-239: caso 07:07-239 (existe) e e2e: tarefa indicada a um grupo.
- **Observabilidade:**
  - **Vem sozinho:** nas rotas novas do `access` e do `task`, a linha, o `requestId`, o trace e as medidas por rota. O `access` fora do ar vira `500` no `task`, com a causa no log uma vez (`TA/out/rest/AccessPeople.java:66` `"o access não respondeu se a pessoa participa do workspace",`).
  - **Log:** `directory_group_changed` e `directory_member_attributes_changed`, em `INFO`, sem pessoa e sem valor de atributo (D38), com o espaço e a operação pelo filtro novo do `access` (D37).
  - **Fato:** o `task.assigned.v1` passa a levar a lista de candidatos (hoje é uma chave: `TP/EventBodies.java:55` `case TaskAssigned assigned -> task(assigned).put("assignee",`), e o histórico diz quantos são.
  - **Medida:** nada novo. A tarefa assumida por alguém de um grupo continua na `HumanWaitTime`; a `UnassignedTasks` entra na 9.4, a primeira fatia em que a tarefa pode nascer sem candidato.
  - **Trace:** os spans das rotas. A caixa de quem está em muitos grupos lê mais partições, e a demora se vê no p95 da rota da caixa.
  - **Tela:** o texto de `not_eligible` com grupo, cargo e unidade, e o de cada código novo do diretório (`SH/api/access-api.ts:150` `export function accessErrorMessage(error: ApiError): string {`).
  - **Arquivos:** AA/in/rest/RequestCapture.java (novo), AA/in/rest/WorkspaceGroupsResource.java, AA/in/rest/WorkspaceMembersResource.java, BFF/access_routes.go (rotas novas com `{workspaceId}`), TC/domain/model/TaskFact.java, TP/EventBodies.java, SH/process/task-activity-text.ts, SH/api/task-errors.ts e SH/api/access-api.ts. Com o filtro, a lacuna 4 do mapa passa a excluir o `access`.
  - **Prova:** RequestCaptureLogContextTest no `access`, copiado do `task`; teste que muda um grupo e um atributo e confere a linha, sem pessoa e sem valor; o nome do span da rota nova no padrão de `apps/backend/access/src/test/java/dev/processplatform/access/adapters/in/rest/TracingTest.java:61` `void namesTheSpanByTheRouteAndKeepsTheReceivedTrace() {`; TPT/EventBodiesTest.java e task-activity-text.spec.ts com vários candidatos.
  - **Conferência local:** mudar um grupo pela tela e achar, pelo `X-Request-Id`, as linhas do BFF, do `access` e a `directory_group_changed`; reatribuir a um grupo e ver o histórico da tarefa.

### 9.3. Resource e ResourceParameter declarados no processo

- **Objetivo:** A pessoa declara Resources com nome, documentação, origem e parâmetros tipados, e a versão publicada os guarda.
- **Depende de:** F1 da parte 1 (#179): declarations, ItemDefinition e diálogo Definições; D05 e D06.
- **Estimativa:** 8. Conta: declarações no documento (2); validação e hash canônico (2); aba Recursos no diálogo Definições e leitura no editor (3); e2e e conformidade (1).
- **Toca arquivos da parte 1:** sim: DocumentReader.java, DocumentWriter.java, document.ts, openapi do process; e os arquivos novos da F1 (PG/Declarations.java, FE/definitions/).
- **Projetos:** process-graph, process-document, process-core, process, backoffice, backoffice-e2e.
- **Requisitos (14):** 01:01-425, 01:01-426, 01:01-427, 03:03-074, 03:03-079, 03:03-080, 03:03-081, 03:03-082, 03:03-083, 03:03-084, 03:03-132, 03:03-133, 07:07-054, 07:07-166.
- **Ordem dentro da fatia:** Modelo e documento; validação; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ResourceDeclaration.java e PG/ResourceParameter.java (novos), PG/Declarations.java (da F1).
  - Documento e validação: PD/DocumentReader.java e DocumentWriter.java; PC/domain/model/ResourceRules.java (novo), GraphValidator.java e CanonicalGraph.java; openapi do process.
  - Painel: FE/definitions/ (aba Recursos), FE/model/document.ts e draft-reading.ts.
  - E2E: E2E/process-resources.spec.ts (novo) e E2E/support/process-service/.
- **Prova por requisito:**
  - 01:01-425: e2e: criar, publicar e reabrir o Resource.
  - 01:01-426: teste: id preservado na ida e volta.
  - 01:01-427: teste ResourceRules: sem name é recusado.
  - 03:03-074: caso: desenho sem id de usuário resolve na execução.
  - 03:03-079: teste: documentation preservada.
  - 03:03-080: e2e: nome de um recurso não humano na tela.
  - 03:03-081: e2e: acrescentar e remover parâmetros.
  - 03:03-082: teste: parâmetro só dentro do Resource, com id e documentation.
  - 03:03-083: teste ResourceRules: name repetido é recusado.
  - 03:03-084: teste ResourceRules: ItemDefinition ou tipo simples; outro é recusado.
  - 03:03-132: teste: name obrigatório e parâmetros 0..*.
  - 03:03-133: teste: name, type e isRequired na ida e volta.
  - 07:07-054: teste: publicar aceita Resource com origem; ADR registra a implantação.
  - 07:07-166: caso com buyerName obrigatório e region opcional.
- **Observabilidade:**
  - **Vem sozinho:** a linha, o trace e as medidas das rotas de rascunho, validação e publicação do `process`; a publicação recusada sai como `422`.
  - **Log, medida e trace:** nada novo, porque a fatia não executa nada: o Resource é dado do documento, lido e validado no núcleo, que não tem logger (`GUIA:194` `Nenhum núcleo tem logger, e a regra é não importar OpenTelemetry`). O sinal de execução começa na 9.4.
  - **Tela:** cada problema marcado no item da aba Recursos, e o aviso do parâmetro sem atributo mapeado, que a consulta não vai usar (D40).
  - **Arquivos:** PC/domain/model/ResourceRules.java (o aviso, com texto) e FE/definitions/ (a marca no item).
  - **Prova:** teste ResourceRules: o aviso sai e não impede a publicação, no padrão de `PC/domain/model/DataRules.java:322` `.warning().about(NodeField.DEFAULT_BRANCH_ID));`; e2e: a marca no item.
  - **Conferência local:** publicar com e sem erro pela tela e ver as duas respostas da rota no dashboard **Serviço**, no `process`. A linha dele sai sem o espaço até a correção da base (D37).

### 9.4. ResourceRole, Performer, HumanPerformer e PotentialOwner executados

- **Objetivo:** Toda atividade recebe uma lista de ResourceRole com referência a Resource; a tarefa de usuário abre com a união dos candidatos, e os demais recursos ficam gravados e visíveis na execução.
- **Depende de:** 9.2 e 9.3; F1.
- **Estimativa:** 13. Conta: catálogo, documento e validação (3); interpretador e simulação (3); worker, contrato, consumidor do task e reatribuição por intervenção (3); seção Responsáveis e diagrama da execução (3); e2e e conformidade (1).
- **Toca arquivos da parte 1:** sim: NodeTypes.java, NodeField.java, NodeType.java, RunStep.java, RunCompiler.java, Interpreter.java, DocumentReader.java, DocumentWriter.java, as duas cópias de node-types.json, openapi de process e de run, document.ts, block-specs.ts, block-notation.ts, properties/; e, pelo desenho da F1, InterpreterWorkflow.java e EventBodies.java.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run, run-worker, run-persistence, contracts, task-core, task, task-consumer, task-persistence, outbox, backoffice, backoffice-e2e.
- **Requisitos (12):** 01:01-428, 01:01-429, 01:01-430, 03:03-073, 03:03-075, 07:07-009, 07:07-042, 07:07-060, 07:07-061, 07:07-160, 07:07-162, 07:07-164.
- **Prepara:** 07:07-041 e 07:07-161 (fecham na 9.6).
- **Ordem dentro da fatia:** Catálogo e documento; validação; interpretador; contrato e worker; consumidor do task; tela; e2e.
- **Arquivos por camada:**
  - Catálogo e interpretador: PG/ResourceRole.java (novo), PG/NodeField.java, FieldType.java, NodeTypes.java, RunStep.java, RunCompiler.java, RunOpenStep.java, RunOpenSteps.java, Assignee.java e StepAssignee.java.
  - Documento e validação: PD/DocumentReader.java, DocumentWriter.java e DocumentValues.java; PC/domain/model/ResourceRules.java, FieldRules.java e Simulation.java.
  - Execução: RW/adapters/in/engine/EffectViews.java e InterpreterWorkflow.java; RC/domain/model/TaskAssignee.java; RA/in/rest/ResolutionAssignee.java; RP/EventBodies.java; openapi do run.
  - Contratos e task: CT/schemas/task.dispatched.v1.json; TQ/adapters/in/queue/Dispatches.java; TC/domain/model/TaskDispatch.java e HumanTask.java.
  - Painel: FE/properties/ (seção Responsáveis no lugar de assignee-field.tsx), FE/model/conversion.ts, block-specs.ts, block-notation.ts, FE/viewer/step-details.ts, FE/simulation-answers.ts.
  - E2E: E2E/process-resource-roles.spec.ts (novo), E2E/support/process-service/node-types.json.
- **Prova por requisito:**
  - 01:01-428: e2e: adicionar ResourceRole, publicar e executar.
  - 01:01-429: teste: id único no processo e levado no despacho.
  - 01:01-430: teste do compilador: resourceRef acha o Resource.
  - 03:03-073: caso: atividade automática com recurso não humano gravado.
  - 03:03-075: caso: duas atividades com o mesmo Resource.
  - 07:07-009: caso e e2e: resources em etapa, automática, envio, para cada e subprocesso.
  - 07:07-042: teste ResourceRules: resourceRef inexistente é recusado.
  - 07:07-060: e2e: Performer como pessoa, grupo, cargo, unidade e o espaço.
  - 07:07-061: teste: id e documentation do Performer.
  - 07:07-160: e2e: os três papéis distintos na tela e na tarefa.
  - 07:07-162: e2e: dois PotentialOwner; ambos veem e um assume.
  - 07:07-164: e2e: processo Buyer com Approve Order e Review Order.
- **Observabilidade:**
  - **Vem sozinho:** o despacho com vários candidatos segue na linha do tempo, na outbox, nos spans `publish` e `process` e na `MessageAge`; a reatribuição por intervenção usa os fatos de incidente que existem.
  - **Fato:** nasce aqui o `run.resources-resolved.v1` (D34), para a atividade sem tarefa, o recurso não humano e o recurso sem resultado. O `task.opened.v1` passa a dizer quantos candidatos a tarefa tem e se ela nasceu reservada para o dono único (D12): a reserva não vira `task.claimed.v1`, que quer dizer que a própria pessoa assumiu (`TC/domain/model/TaskFact.java:141` `/** A pessoa do fato assumiu a tarefa. */`).
  - **Log:** "Recurso sem resultado", com o motivo `card_without_assignee`, o único vazio possível antes das expressões: `WARN` na tarefa que ficou sem candidato e `INFO` nos outros casos.
  - **Medida:** `UnassignedTasks` (D35), na criação da tarefa. A aplicação `task-consumer` já tem o bloco EMF (`apps/backend/task/consumer/src/main/resources/application.properties:49` `quarkus.log.category."dev.processplatform.metrics".handlers=emf`).
  - **Trace:** nada novo. O contexto segue pela projeção e pelo envelope.
  - **Tela:** o texto do fato novo na linha do tempo, o da abertura reservada no histórico e a marca da tarefa sem candidato (seção 4.10).
  - **Arquivos:** RW/adapters/in/engine/EffectView.java, EffectTranslation.java e InterpreterWorkflow.java; RC/domain/model/InterpreterEffect.java, ProcessRun.java e RunFact.java; RP/EventBodies.java; OX/MetricLines.java (o nome da medida), TP/DynamoTasks.java e TP/EventBodies.java; TC/domain/model/TaskFact.java; CT/examples/task.dispatched.v1/valid/ (um exemplo com `candidates` vazio); SH/process/timeline-text.ts e task-activity-text.ts; o dashboard, só com a opção A da D39.
  - **Prova:** a medida no padrão de `TPT/DynamoTasksMetricTest.java:43` `void measuresTheHumanWaitFromTheOpeningToTheDecision() throws Exception {`, com 1 no vazio e 0 nas outras; o corpo do fato no EventBodiesTest da run-persistence; o texto em timeline-text.spec.ts; a linha com o `RWT/CapturedLog.java:27` `public static CapturedLog of(Class<?> source) {`, que hoje nenhum teste do InterpreterWorkflow usa; teste do contrato com o vazio (risco 2).
  - **Conferência local:** iniciar um processo num cartão sem responsável, ver o motivo na linha do tempo, a linha no Loki e a medida em `{service_name="task-consumer"} |= "UnassignedTasks"`.

### 9.5. Atribuição por expressão e atributos de instância nas expressões

- **Objetivo:** A pessoa escreve a ResourceAssignmentExpression que devolve pessoas, papéis, grupos, cargos ou unidades; o worker resolve o resultado no diretório na ativação; e outras expressões leem actualOwner, taskPriority e state.
- **Depende de:** 9.4 (e 9.1 para os atributos); D09, D10 e D11.
- **Estimativa:** 13. Conta: avaliação das expressões no interpretador e raiz atividades (3); validação de expressão e resultType (1); rota de consulta no access, escopo de máquina e Terraform (3); atividade do worker, marcador, replay e conjunto vazio (3); campo na tela, e2e e conformidade (3).
- **Toca arquivos da parte 1:** sim: RunStep.java, Interpreter.java, DocumentReader.java, DocumentWriter.java, openapi de process e de run, properties/; e, pelo desenho da F1, InterpreterWorkflow.java.
- **Projetos:** process-graph, process-cel, process-document, process-core, process, run-core, run, run-worker, run-persistence, access-core, access, infra-local-platform, infra-local-services, task-core, task, backoffice, backoffice-e2e.
- **Requisitos (10):** 01:01-431, 07:07-043, 07:07-044, 07:07-045, 07:07-048, 07:07-049, 07:07-050, 07:07-051, 07:07-152, 07:07-153.
- **Ordem dentro da fatia:** Porta de expressão e process-cel; interpretador; validação; rota no access; atividade do worker; tela; e2e.
- **Arquivos por camada:**
  - Interpretador: PGP/ExpressionEngine.java (raiz nova), packages/process-cel, PG/RunStepData.java, RunStep.java, Interpreter.java.
  - Documento e validação: PD/DocumentReader.java e DocumentWriter.java; PC/domain/model/ResourceRules.java e DataRules.java.
  - access: AC/application/service/ResolveDirectoryQuery.java (novo), AA/in/rest/DirectoryResolutionsResource.java (novo), AA/in/rest/AccessTokenClaims.java, openapi do access.
  - Execução e task: RW/adapters/out/rest/AccessClient.java (novo), RW/adapters/in/engine/ (atividade ResolveResources), EffectViews.java e InterpreterWorkflow.java, apps/backend/run/worker/src/test/resources/histories/resources.json (novo); CT/schemas/task.dispatched.v1.json; TC/domain/model/TaskAssignee.java; openapi do run.
  - Infraestrutura: TF/platform/identity.tf (escopo directory.read no client do run) e TF/services/services.auto.tfvars (ACCESS_BASE_URL).
  - Painel: FE/properties/ (expressão e tipo devolvido), FE/model/expression-roots.ts.
  - E2E: E2E/process-resource-expressions.spec.ts (novo).
- **Prova por requisito:**
  - 01:01-431: teste do interpretador com ResourceAssignmentExpression.
  - 07:07-043: teste ResourceRules: resourceRef com expressão é recusado.
  - 07:07-044: e2e: escrever a expressão e executar.
  - 07:07-045: teste ResourceRules: expressão com resourceRef é recusada.
  - 07:07-048: teste: resultado que não é pessoa nem agrupamento vale vazio.
  - 07:07-049: caso: duas expressões, vários candidatos.
  - 07:07-050: teste: id e expression na ida e volta.
  - 07:07-051: teste ResourceRules: sem expression é recusado.
  - 07:07-152: caso: expressão lê atividades.<chave>.state.
  - 07:07-153: caso: decisão depois da tarefa lê atividades.<chave>.actualOwner.
- **Observabilidade:**
  - **Vem sozinho:** os spans da `ResolveResources` e da chamada, o `WARN` do SDK por tentativa que falha, e a linha, o trace e as medidas da rota da consulta no `access`. O token de máquina recusado chega ao worker como `query_failed`, e o status fica na linha do `access`.
  - **Log:** a linha "Recurso sem resultado" ganha `expression_failed`, `invalid_result`, `query_failed`, `unknown_reference` e `no_member` (D33), e a linha do corte no teto entra aqui (D42). O e-mail que a expressão devolve não aparece em nenhuma delas, e vai no corpo da consulta, e não no caminho, porque o span sai do serviço com o caminho cru (`apps/backend/AGENTS.md:28` `O span sai do serviço com o caminho e a query crus`).
  - **Fato:** o `run.resources-resolved.v1` leva a quantidade e o motivo de cada pedido.
  - **Medida:** nada novo. O volume, o erro e a demora da consulta estão no dashboard **Serviço**, no `access`; as tarefas que ficaram sem ninguém, na `UnassignedTasks`.
  - **Trace:** a chamada ao `access` dentro do `CallerTrace` e com o `correlationId` em `X-Request-Id` (D36).
  - **Tela:** o texto de cada motivo na linha do tempo da execução.
  - **Arquivos:** RW/adapters/out/rest/AccessClient.java e o adaptador que o chama (novos), RW/adapters/in/engine/InterpreterWorkflow.java, a resposta de AA/in/rest/DirectoryResolutionsResource.java com o motivo, openapi do access, SH/process/timeline-text.ts, e RWT/adapters/in/engine/RecordedHistoriesReplayTest.java e WorkflowTracingReplayTest.java (a história `resources` nas duas listas).
  - **Prova:** a chamada no trace da mensagem, no padrão de `RWT/config/TracingTest.java:99` `void callsTheProcessInTheTraceOfTheMessageWithAndWithoutAStoredToken() {`, com o `X-Request-Id` recebido; o replay com os interceptors em `RWT/adapters/in/engine/WorkflowTracingReplayTest.java:166` `void replaysTheRecordedHistoriesWithTheInterceptorsAndOpensNoSpan() {`; um caso por motivo, com a linha e sem o e-mail; teste do `access` com os dois motivos dele.
  - **Conferência local:** rodar um processo com a expressão certa e outro com um grupo que não existe; achar as duas execuções pelo `requestId` do início, ver o trace até o `access` e o motivo na tela e em `{service_name="run-worker", level="WARN"}`.

### 9.6. Consulta parametrizada do Resource e ResourceParameterBinding

- **Objetivo:** Cada ResourceRole liga valores da instância aos parâmetros do Resource, e o worker resolve os usuários reais no diretório na ativação da etapa.
- **Depende de:** 9.5 (rota de consulta e atividade do worker) e 9.2 (atributos); D08.
- **Estimativa:** 8. Conta: bindings no documento e na validação (2); avaliação dos bindings no interpretador (2); filtro por atributo e sobreposição na consulta do access (1); tela dos parâmetros e registro na execução (2); e2e e conformidade (1).
- **Toca arquivos da parte 1:** sim: RunStep.java, RunCompiler.java, Interpreter.java, DocumentReader.java, DocumentWriter.java, openapi de process e de run, properties/.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run, run-worker, run-persistence, access-core, access, backoffice, backoffice-e2e.
- **Requisitos (16):** 03:03-076, 03:03-077, 03:03-078, 03:03-085, 07:07-041, 07:07-046, 07:07-047, 07:07-052, 07:07-053, 07:07-055, 07:07-056, 07:07-057, 07:07-058, 07:07-059, 07:07-161, 07:07-167.
- **Ordem dentro da fatia:** Documento e validação; interpretador; filtro no access; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/ResourceParameterBinding.java (novo), PG/ResourceRole.java, RunStep.java, RunCompiler.java; PD/DocumentReader.java e DocumentWriter.java; PC/domain/model/ResourceRules.java.
  - access: AC/application/service/ResolveDirectoryQuery.java (filtro por atributo e valor fixo), openapi do access.
  - Execução: RW/adapters/in/engine/ (parâmetros na atividade ResolveResources) e RP/ (registro dos candidatos e da falha), openapi do run.
  - Painel e e2e: FE/properties/ (bindings), FE/viewer/ (candidatos e falha da consulta), E2E/process-resource-queries.spec.ts (novo).
- **Prova por requisito:**
  - 03:03-076: e2e: Resource parametrizado resolve candidatos.
  - 03:03-077: caso: binding lê etapas e entrada.
  - 03:03-078: teste do access: a consulta devolve as pessoas filtradas.
  - 03:03-085: teste ResourceRules: obrigatório sem binding é recusado.
  - 07:07-041: e2e: ResourceRole com id, name, expressão e parâmetros numa automática.
  - 07:07-046: teste: bindings na ida e volta.
  - 07:07-047: teste ResourceRules: binding sem resourceRef é recusado.
  - 07:07-052: caso: parâmetro calculado de dado da instância.
  - 07:07-053: teste do access: parâmetro sem mapa ignorado; valor fixo sobrepõe.
  - 07:07-055: teste do worker: consulta devolve um ou vários.
  - 07:07-056: caso: falha vale vazio; e2e: só quem tem tasks:assign vê.
  - 07:07-057: teste: binding com id na ida e volta.
  - 07:07-058: teste ResourceRules: parameterRef inexistente é recusado.
  - 07:07-059: caso: expression do binding avaliada na ativação.
  - 07:07-161: teste: HumanPerformer com referência, expressão e parâmetros.
  - 07:07-167: caso: região e comprador lidos da entrada ligados aos parâmetros.
- **Observabilidade:**
  - **Vem sozinho:** a mesma atividade e a mesma rota da 9.5, com os spans e as medidas delas.
  - **Log:** o motivo `filtered_out`, com os nomes dos parâmetros que filtraram, sem os valores.
  - **Fato:** o `run.resources-resolved.v1` diz, por parâmetro, o nome e o que aconteceu com ele: usado, sobreposto pelo valor fixo da origem ou ignorado por não ter atributo mapeado (D08, D40).
  - **Medida e trace:** nada novo, porque a fatia não cria rota, mensagem nem atividade.
  - **Tela:** na execução, os candidatos, os parâmetros pelo nome e a falha da consulta; na linha do tempo, o texto do motivo.
  - **Arquivos:** AC/application/service/ResolveDirectoryQuery.java (o motivo e os parâmetros como valor), RW/adapters/in/engine/InterpreterWorkflow.java, RP/EventBodies.java, FE/viewer/ e SH/process/timeline-text.ts.
  - **Prova:** teste do `access`: parâmetro ignorado e sobreposto voltam pelo nome; EventBodiesTest da run-persistence: o corpo não leva valor de parâmetro; timeline-text.spec.ts; e2e process-resource-queries: a falha da consulta na tela da execução.
  - **Conferência local:** rodar a consulta com um atributo que ninguém tem e ver `filtered_out`, com a chave, na linha do tempo e no Loki.

### 9.7. Recursos do Process

- **Objetivo:** A pessoa define quem responde pelo processo; a execução mostra, e nenhuma atividade herda.
- **Depende de:** 9.4; D16 e D27.
- **Estimativa:** 5. Conta: membro process no documento e validação (1); avaliação no início e registro na execução (2); tela do editor e da execução (1); e2e e conformidade (1).
- **Toca arquivos da parte 1:** sim: Graph.java, DocumentReader.java, DocumentWriter.java, Interpreter.java, document.ts, openapi de process e de run.
- **Projetos:** process-graph, process-document, process-core, process, run-core, run, run-worker, run-persistence, backoffice, backoffice-e2e.
- **Requisitos (2):** 04:04-142, 04:04-143.
- **Ordem dentro da fatia:** Documento; validação; interpretador e run; telas; e2e.
- **Arquivos por camada:**
  - Modelo e documento: PG/Graph.java (ou o registro do processo), PD/DocumentReader.java e DocumentWriter.java, PC/domain/model/CanonicalGraph.java.
  - Execução: PG/Interpreter.java, RP/ (item da execução), openapi do run.
  - Painel e e2e: FE/process-editor.tsx, FE/model/document.ts, FE/execucao/, E2E/process-resources.spec.ts.
- **Prova por requisito:**
  - 04:04-142: e2e: recurso do processo aparece na execução.
  - 04:04-143: caso: recurso do processo não vira candidato de tarefa.
- **Observabilidade:**
  - **Vem sozinho:** a avaliação no início fica no trace do início da execução, com a `ResolveResources` quando há consulta.
  - **Fato:** o `run.resources-resolved.v1` no início, sem ativação, marcado como do processo (D16, D34).
  - **Log:** "Recurso sem resultado", sem etapa: `WARN` na falha e `INFO` no vazio, porque nenhuma tarefa espera por ele e a execução segue.
  - **Medida:** nada novo. A `UnassignedTasks` conta tarefa, e o recurso do processo não vira candidato (04:04-143).
  - **Tela:** o texto do fato ("Responsáveis pelo processo") e a seção da execução.
  - **Arquivos:** PG/Interpreter.java (o resultado como valor), RW/adapters/in/engine/InterpreterWorkflow.java, RP/EventBodies.java e SH/process/timeline-text.ts.
  - **Prova:** EventBodiesTest da run-persistence, com o fato sem ativação; timeline-text.spec.ts; e2e process-resources: o recurso do processo na linha do tempo.
  - **Conferência local:** iniciar um processo com e sem quem responda por ele e ver o fato na linha do tempo das duas execuções.

### 9.8. implementation, renderings e prioridade da User Task

- **Objetivo:** A tarefa de usuário declara a tecnologia, as renderings (com name, subject e description por idioma) e a prioridade, e a tela da decisão as desenha.
- **Depende de:** F1 (catálogo 6) e 9.1; D17, D18, D19 e D21.
- **Estimativa:** 8. Conta: campos no documento e no catálogo (2); validação (1); parâmetros de apresentação e prioridade no interpretador (2); contrato, task e desenho na tela da decisão (2); e2e (1).
- **Toca arquivos da parte 1:** sim: NodeTypes.java, NodeField.java, DocumentReader.java, DocumentWriter.java, RunStep.java, RunCompiler.java, as duas cópias de node-types.json, openapi do process, block-specs.ts, properties/.
- **Projetos:** process-graph, process-document, process-core, process, run-worker, contracts, task-core, task, task-consumer, task-persistence, backoffice, backoffice-e2e.
- **Requisitos (11):** 01:01-424, 07:07-147, 07:07-148, 07:07-149, 07:07-150, 07:07-151, 07:07-154, 07:07-155, 07:07-156, 07:07-158, 07:07-159.
- **Ordem dentro da fatia:** Documento e catálogo; validação; interpretador; contrato e task; tela; e2e.
- **Arquivos por camada:**
  - Modelo: PG/Rendering.java (novo), PG/NodeField.java, FieldType.java, NodeTypes.java, RunStep.java, RunCompiler.java; PD/DocumentReader.java e DocumentWriter.java; PC/domain/model/RenderingRules.java (novo).
  - Execução e task: RW/adapters/in/engine/EffectViews.java; CT/schemas/task.dispatched.v1.json; TQ/adapters/in/queue/Dispatches.java; TC/domain/model/TaskForm.java; TP/JsonText.java ou o item do formulário; openapi do task.
  - Painel e e2e: FE/properties/, FE/model/block-specs.ts, SH/process/task-decision-dialog.tsx, E2E/process-task-presentation.spec.ts (novo).
- **Prova por requisito:**
  - 01:01-424: ida e volta do documento; e2e: apresentação desenhada na tarefa.
  - 07:07-147: teste de validação: valores aceitos e URI recusado.
  - 07:07-148: e2e: subject e description com parâmetro na tarefa.
  - 07:07-149: teste: userTask leva implementation e renderings.
  - 07:07-150: teste: padrão ##unspecified.
  - 07:07-151: e2e: duas apresentações (pt-BR e en).
  - 07:07-154: e2e: prioridade do desenho, alteração e selo na caixa.
  - 07:07-155: e2e: a tela desenha a apresentação.
  - 07:07-156: teste: nenhuma, uma e duas renderings.
  - 07:07-158: teste: idioma e tipo desconhecido guardados.
  - 07:07-159: teste: conteúdo desconhecido preservado.
- **Observabilidade:**
  - **Vem sozinho:** os campos novos seguem no `task.dispatched.v1`, com o trace, a idade e a recusa pelo esquema que ele já tem (`OX/OutboxPublisher.java:129` `LOG.errorf("Outbox event rejected and not published eventId=%s type=%s"`).
  - **Log:** "Apresentação incompleta", em `WARN`, quando a prioridade ou um parâmetro da apresentação não se calcula na execução (D41), com o nome do campo e sem o valor.
  - **Fato:** o `task.opened.v1` leva a prioridade que veio do desenho, para o histórico começar com o valor antes da primeira alteração.
  - **Medida:** nada novo. A prioridade não vira propriedade da `HumanWaitTime` (D35).
  - **Trace:** nada novo.
  - **Tela:** o aviso da rendering que a plataforma não desenha (D40), o erro do `implementation` recusado, com o motivo (D17), e o texto da abertura com a prioridade.
  - **Arquivos:** PC/domain/model/RenderingRules.java (aviso e erros), RW/adapters/in/engine/InterpreterWorkflow.java, TC/domain/model/TaskFact.java, TP/EventBodies.java, CT/examples/task.dispatched.v1/valid/ (um exemplo com os campos novos) e SH/process/task-activity-text.ts.
  - **Prova:** teste RenderingRules: o tipo desconhecido avisa e publica; teste do InterpreterWorkflow com o CapturedLog: a expressão que falha escreve a linha, e a tarefa abre; TPT/EventBodiesTest.java; task-activity-text.spec.ts.
  - **Conferência local:** abrir uma tarefa com a prioridade do desenho e ver o selo e o histórico; provocar a expressão que falha e ver a linha no Loki.

### 9.9. Manual Task com recursos

- **Objetivo:** A Manual Task que a parte 8 cria recebe ResourceRole, e os dois tipos de tarefa com envolvimento humano ficam provados.
- **Depende de:** parte 8 (#163) e 9.4.
- **Estimativa:** 2. Conta: resources e validação no tipo novo (1); e2e dos dois tipos de tarefa humana (1).
- **Toca arquivos da parte 1:** sim: NodeTypes.java e as duas cópias de node-types.json (se a parte 8 não os deixar prontos).
- **Projetos:** process-graph, process-core, backoffice-e2e.
- **Requisitos (1):** 07:07-139.
- **Ordem dentro da fatia:** Catálogo; validação; e2e.
- **Arquivos por camada:**
  - PG/NodeTypes.java; PC/domain/model/ResourceRules.java; E2E/process-resource-roles.spec.ts.
- **Prova por requisito:**
  - 07:07-139: e2e: Manual Task e User Task com responsáveis.
- **Observabilidade:**
  - **Vem sozinho:** a Manual Task com `resources` usa o compilador, o fato, a linha e a medida da 9.4, sem código próprio.
  - **Log, fato, medida e trace:** nada novo, porque a fatia só liga o campo no tipo novo e valida. O que a execução da Manual Task registra (com ou sem confirmação) é da parte 8, que a cria.
  - **Tela:** os problemas da validação no bloco, com os textos da ResourceRules.
  - **Arquivos:** nenhum além dos da fatia.
  - **Prova:** caso da 9.4 repetido com a Manual Task: o fato da resolução e, se ela abre tarefa, a `UnassignedTasks`.
  - **Conferência local:** executar os dois tipos de tarefa com responsáveis e ver os candidatos na linha do tempo das duas.

## 6. Riscos

1. **Arquivos da parte 1**: as fatias 9.3 a 9.8 mexem em `NodeTypes`, `NodeField`, `RunStep`, `RunCompiler`, `Interpreter`, no leitor e escritor do documento, nos OpenAPI de `process` e `run` e no editor. Começar antes de a F1 entrar na `main` gera conflito grande. A lista de arquivos da parte 1 usada para ordenar as fatias não cita `InterpreterWorkflow.java` nem `EventBodies.java`, mas o desenho da parte 1 os muda (`tmp/bpmn-13/partes/01-mensagens-sinais-erros.md:601`).
2. **Permissão a mais**: consumidor que ignore o conjunto vazio abre a tarefa a qualquer membro (seção 4.7). A 9.4 tem de ter teste de contrato para o vazio.
3. **Determinismo**: a consulta precisa de marcador `getVersion` e de história de replay.
4. **Foto da consulta**: o candidato de consulta parametrizada não muda se o atributo do membro mudar depois da ativação (D09); quem distribui reatribui.
5. **Credencial**: o client do `run` passa a ler o diretório; o escopo libera só a rota de consulta, que devolve ids, sem e-mail.
6. **Tabela do `task`**: a transação cresce com os candidatos; o teto de 20 referências precisa de teste.
7. **Dados pessoais**: e-mail e atributo de membro não vão para log, trace nem mensagem de erro.
8. **Atributos livres**: chave digitada errada faz a consulta voltar vazia; a tela do Resource oferece as chaves que existem no espaço.
9. **Dois caminhos**: `assignee` e `resources` convivem no compilador; o teste de versão publicada antiga fixa o comportamento. Um rascunho convertido e publicado de novo muda no responsável do cartão sem pessoa (D10, D15).
10. **Tamanho**: 9.4 e 9.6 podem passar de 100 commits; dividem-se em modelo e execução.
11. **Escopo**: o diretório (D07 e D08) é plataforma nova. Começar a 9.2 sem a resposta do mantenedor pode virar retrabalho.
12. **Tarefa parada sem aviso**: a tarefa sem candidato, e a que aponta um grupo sem ninguém, esperam alguém olhar. A primeira aparece na caixa de quem distribui, na linha e na `UnassignedTasks`; a segunda, só na tela e na espera (seção 4.11). Nenhuma avisa alguém enquanto não houver alarme (D39).

## 7. O que não foi conferido

- Nenhum teste, build, e2e ou execução no Floci ou no navegador rodou neste passo.
- O que a sessão da parte 1 já mudou nas worktrees dela não foi lido. Não havia PR aberto nem branch remota das issues GH-156, GH-163, GH-164, GH-170 e GH-179 na consulta feita; o conflito de arquivos foi avaliado pelo desenho da parte 1.
- As ausências vêm da conferência (busca textual e leitura dos modelos), e não de releitura de todo o código para cada requisito.
- A figura 13.2 (ciclo de vida da Activity) é imagem; os nomes dos estados vêm do texto ao redor.
- A especificação 2.0.2 não foi obtida; tudo é da 2.0 (formal/2011-01-03).
- Do WS-HumanTask 1.0 e 1.1 foram lidos só os trechos citados. A cópia do 1.0 veio do repositório Apache (projeto HISE), e não do site dos autores.
- A forma de um token de máquina ser aceito pelo `access` (validação do `AccessTokenClaims`) não foi lida por inteiro; o desenho segue o que o `process` faz.
- Os OpenAPI de `run` e `process` não foram lidos por inteiro.
- A persistência do `access` não foi lida: o desenho supõe só que um item novo cabe na tabela dele sem índice novo, e a 9.2 confirma.
- Os nomes de arquivo novos são propostos; os existentes foram conferidos.
- A estimativa é em pontos, sem medida de tempo, e não foi calibrada com fatia já entregue da entrega 13.
- A reclassificação de 01:01-430 e 07:07-162 é julgamento da conferência; pelo critério "o comportamento basta", as contagens voltam a 29, 33 e 10.
- Da seção 4.11: nenhum sinal foi visto rodando, porque a pilha local está parada; as consultas do Loki não foram executadas; a captura da linha do InterpreterWorkflow com o CapturedLog não foi tentada; e não há teste do `traceparent` no item que uma atividade do workflow grava, de que depende o link entre a execução e a mensagem da tarefa.

## Anexo: os 72 requisitos, com estado, citação, fatia e prova

Citação: arquivo, linha e trecho da `main` (`8adf06af9`). Nos ausentes, é o ponto do código mais próximo; a ausência vem da busca e da leitura.

| Requisito | Estado   | Elemento                                                           | Citação                                                                                                                                                                                           | O que falta                                                                                                                                                                                                                     | Fatia | Prova                                                                      |
| --------- | -------- | ------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----- | -------------------------------------------------------------------------- |
| 01:01-424 | parcial  | Rendering [sub-classe Common Executable, classes de apoio]         | `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`; `FE/properties/block-fields.tsx:260` `const fields = FIELDS_BY_KIND[kindOf(node)].fi...`                              | A tela é montada dos campos da etapa (StepField); não há o elemento Rendering.                                                                                                                                                  | 9.8   | ida e volta do documento; e2e: apresentação desenhada na tarefa            |
| 01:01-425 | parcial  | Resource [sub-classe Common Executable, classes de apoio]          | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `FE/properties/assignee-field.tsx:22` `{ value: 'role', label: 'Um papel do espaço' }...`                              | Não há elemento Resource: a atividade grava só kind e id de um papel ou de uma pessoa do workspace, sem definição própria nem parâmetros.                                                                                       | 9.3   | e2e: criar, publicar e reabrir o Resource                                  |
| 01:01-426 | parcial  | Resource [sub-classe Common Executable, classes de apoio]          | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`                                     | O único id é o do papel (RoleId) ou o da pessoa; o elemento Resource, com id próprio, não existe.                                                                                                                               | 9.3   | teste: id preservado na ida e volta                                        |
| 01:01-427 | parcial  | Resource [sub-classe Common Executable, classes de apoio]          | `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`; `AC/domain/model/Role.java:23` `name = DisplayName.require(name, "papel");`                                   | O nome existe no papel do access e na pessoa; falta o name de um elemento Resource.                                                                                                                                             | 9.3   | teste ResourceRules: sem name é recusado                                   |
| 01:01-428 | parcial  | ResourceRole [sub-classe Common Executable, classes de apoio]      | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`                                            | Um responsável único por atividade de pessoa (mais o da reatribuição por vencimento e o da compensação); não há lista de ResourceRole, performers, donos potenciais, nem ResourceRole no processo ou como executor das demai... | 9.4   | e2e: adicionar ResourceRole, publicar e executar                           |
| 01:01-429 | ausente  | ResourceRole [sub-classe Common Executable, classes de apoio]      | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PD/DocumentValues.java:194` `return new Assignee(path.member("kind").text(a...`                                       | O responsável é um valor do bloco, sem identificador próprio de ResourceRole.                                                                                                                                                   | 9.4   | teste: id único no processo e levado no despacho                           |
| 01:01-430 | parcial  | ResourceRole [sub-classe Common Executable, classes de apoio]      | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`                                            | O responsável referencia um papel ou uma pessoa do workspace, e não um Resource (que não existe, ver 01:01-425 e 03:03-073), e só em Tarefa humana e Aprovação.                                                                 | 9.4   | teste do compilador: resourceRef acha o Resource                           |
| 01:01-431 | parcial  | ResourceRole [sub-classe Common Executable, classes de apoio]      | `PG/StepAssignee.java:25` `CARD_ASSIGNEE("card-assignee");`; `RW/adapters/in/engine/EffectViews.java:153` `case CARD_ASSIGNEE -> cardAssignee == null`                                            | A única atribuição calculada é a regra fixa do responsável do cartão; o modelador não escreve expressão.                                                                                                                        | 9.5   | teste do interpretador com ResourceAssignmentExpression                    |
| 03:03-073 | parcial  | Resource                                                           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Só há recurso humano (papel, pessoa, responsável do cartão): responsável de Tarefa humana e Aprovação, da reatribuição por vencimento e da compensação (esta também em Tarefa automatizada e Enviar mensagem). Não há Resour... | 9.4   | caso: atividade automática com recurso não humano gravado                  |
| 03:03-074 | parcial  | Resource (definição abstrata)                                      | `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`; `TC/domain/model/TaskAssignee.java:86` `return roles.contains(role);`                                         | O papel já é uma definição abstrata, resolvida em execução por quem tem o papel; não há Resource abstrato além do papel humano.                                                                                                 | 9.3   | caso: desenho sem id de usuário resolve na execução                        |
| 03:03-075 | parcial  | Resource (compartilhamento entre Activities)                       | `TC/domain/model/TaskAssignee.java:86` `return roles.contains(role);`; `FE/properties/assignee-field.tsx:22` `{ value: 'role', label: 'Um papel do espaço' }...`                                  | Várias Tarefas humanas e Aprovações podem apontar o mesmo papel; os demais tipos de atividade não têm recurso executor, e não há Resource próprio.                                                                              | 9.4   | caso: duas atividades com o mesmo Resource                                 |
| 03:03-076 | ausente  | ResourceParameter                                                  | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`                                        | Resource com ResourceParameters que formam consultas ao diretório em execução.                                                                                                                                                  | 9.6   | e2e: Resource parametrizado resolve candidatos                             |
| 03:03-077 | ausente  | Activity que referencia Resource parametrizado (binding)           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`                                            | Na atividade, ligar a cada parâmetro do Resource um valor do escopo (expressão).                                                                                                                                                | 9.6   | caso: binding lê etapas e entrada                                          |
| 03:03-078 | ausente  | Resource (consulta que resolve os recursos reais)                  | `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`; `TC/domain/model/TaskAssignee.java:86` `return roles.contains(role);`                                            | Resolver os usuários reais pela consulta dos parâmetros do Resource; hoje a resolução é fixa (pessoa, papel ou qualquer membro).                                                                                                | 9.6   | teste do access: a consulta devolve as pessoas filtradas                   |
| 03:03-079 | parcial  | Resource (herança)                                                 | `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`; `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                     | O papel do access tem id e nome; não há um Resource com os atributos de BaseElement (id, documentation, extensões).                                                                                                             | 9.3   | teste: documentation preservada                                            |
| 03:03-080 | parcial  | Resource.name                                                      | `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`; `AC/domain/model/Role.java:23` `name = DisplayName.require(name, "papel");`                                   | O nome existe no papel e na pessoa, escolhidos na tela; falta o name num elemento Resource que sirva também a recurso não humano.                                                                                               | 9.3   | e2e: nome de um recurso não humano na tela                                 |
| 03:03-081 | ausente  | Resource.resourceParameters                                        | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`                                     | Lista resourceParameters no Resource, editável na tela.                                                                                                                                                                         | 9.3   | e2e: acrescentar e remover parâmetros                                      |
| 03:03-082 | ausente  | ResourceParameter (herança)                                        | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | ResourceParameter como filho do Resource, com os atributos de BaseElement.                                                                                                                                                      | 9.3   | teste: parâmetro só dentro do Resource, com id e documentation             |
| 03:03-083 | ausente  | ResourceParameter.name                                             | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | ResourceParameter.name.                                                                                                                                                                                                         | 9.3   | teste ResourceRules: name repetido é recusado                              |
| 03:03-084 | ausente  | ResourceParameter.type (ItemDefinition)                            | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepField.java:40` `public static final Set<String> TYPES = Set.of...`                                             | ResourceParameter.type apontando para ItemDefinition; os únicos tipos de dado da main são os dos campos de formulário.                                                                                                          | 9.3   | teste ResourceRules: ItemDefinition ou tipo simples; outro é recusado      |
| 03:03-085 | ausente  | ResourceParameter.isRequired                                       | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | ResourceParameter.isRequired, exigindo o binding na atividade quando obrigatório.                                                                                                                                               | 9.6   | teste ResourceRules: obrigatório sem binding é recusado                    |
| 03:03-132 | parcial  | Resource (XSD tResource)                                           | `AC/domain/model/Role.java:14` `public record Role(RoleId id, String name, Set...`; `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                     | O papel tem nome obrigatório, mas não é o elemento resource: não é um RootElement do processo, não tem resourceParameter e não há XML.                                                                                          | 9.3   | teste: name obrigatório e parâmetros 0..*                                  |
| 03:03-133 | ausente  | ResourceParameter (XSD tResourceParameter)                         | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | resourceParameter com name, type (QName) e isRequired.                                                                                                                                                                          | 9.3   | teste: name, type e isRequired na ida e volta                              |
| 04:04-142 | ausente  | Process.resources                                                  | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edg...`; `FE/model/document.ts:21` `readonly lanes: readonly Lane[];`                                                              | resources [0..*] no processo, com indivíduo, grupo, papel, cargo ou organização responsável, e efeito na tela e na execução.                                                                                                    | 9.7   | e2e: recurso do processo aparece na execução                               |
| 04:04-143 | ausente  | Process.resources não determina recursos das Activities            | `PG/Graph.java:18` `public record Graph(List<Node> nodes, List<Edg...`; `PG/RunCompiler.java:121` `return RunStep.filled(lane.name());`                                                           | Ao criar Process.resources, o recurso do processo não pode virar responsável das atividades; cobrir com validação e teste.                                                                                                      | 9.7   | caso: recurso do processo não vira candidato de tarefa                     |
| 07:07-009 | parcial  | Activity.resources                                                 | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Um responsável único (papel, pessoa ou responsável do cartão) em Tarefa humana e Aprovação; sem lista, grupo, posição ou organização, e sem recurso executor nas demais atividades (Tarefa automatizada e Enviar mensagem só... | 9.4   | caso e e2e: resources em etapa, automática, envio, para cada e subprocesso |
| 07:07-041 | parcial  | ResourceRole                                                       | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`                                            | ResourceRole aparece só como o responsável de Tarefa humana e Aprovação: sem id, documentação, expressão nem parâmetros.                                                                                                        | 9.6   | e2e: ResourceRole com id, name, expressão e parâmetros numa automática     |
| 07:07-042 | parcial  | ResourceRole.resourceRef                                           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Referência a papel ou pessoa em Tarefa humana e Aprovação; sem cadastro de Resource nem referência nas demais atividades.                                                                                                       | 9.4   | teste ResourceRules: resourceRef inexistente é recusado                    |
| 07:07-043 | parcial  | ResourceRole.resourceRef x resourceAssignmentExpression            | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | A exclusão vale por construção (há um só kind); sem resourceAssignmentExpression, a regra não é exercida.                                                                                                                       | 9.5   | teste ResourceRules: resourceRef com expressão é recusado                  |
| 07:07-044 | parcial  | ResourceRole.resourceAssignmentExpression                          | `PG/StepAssignee.java:25` `CARD_ASSIGNEE("card-assignee");`; `RW/adapters/in/engine/EffectViews.java:153` `case CARD_ASSIGNEE -> cardAssignee == null`                                            | Só a opção fixa do responsável do cartão; não há ResourceAssignmentExpression escrita pelo modelador.                                                                                                                           | 9.5   | e2e: escrever a expressão e executar                                       |
| 07:07-045 | parcial  | ResourceRole.resourceAssignmentExpression x resourceRef            | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:25` `CARD_ASSIGNEE("card-assignee");`                                                            | A exclusão vale por construção; sem expressão livre, a regra não é exercida.                                                                                                                                                    | 9.5   | teste ResourceRules: expressão com resourceRef é recusada                  |
| 07:07-046 | ausente  | ResourceRole.resourceParameterBindings                             | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `CT/schemas/task.dispatched.v1.json:474` `"enum": ["person", "role"]`                                                  | Não há binding de parâmetros na atribuição.                                                                                                                                                                                     | 9.6   | teste: bindings na ida e volta                                             |
| 07:07-047 | ausente  | ResourceRole.resourceParameterBindings                             | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/NodeField.java:15` `public enum NodeField {`                                                                       | Sem bindings, a regra de só aceitá-los com resourceRef não é verificada.                                                                                                                                                        | 9.6   | teste ResourceRules: binding sem resourceRef é recusado                    |
| 07:07-048 | parcial  | ResourceRole (atribuição por Expression)                           | `RW/adapters/in/engine/EffectViews.java:153` `case CARD_ASSIGNEE -> cardAssignee == null`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                              | Só o responsável do cartão é resolvido em execução; não há expressão do modelador que devolva usuários ou grupos.                                                                                                               | 9.5   | teste: resultado que não é pessoa nem agrupamento vale vazio               |
| 07:07-049 | ausente  | ResourceRole (atribuição por Expression)                           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`                                        | A atribuição resolve um único responsável; não há vários Resources retornados por expressões.                                                                                                                                   | 9.5   | caso: duas expressões, vários candidatos                                   |
| 07:07-050 | ausente  | ResourceAssignmentExpression                                       | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Não há o elemento ResourceAssignmentExpression.                                                                                                                                                                                 | 9.5   | teste: id e expression na ida e volta                                      |
| 07:07-051 | ausente  | ResourceAssignmentExpression.expression                            | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:25` `CARD_ASSIGNEE("card-assignee");`                                                            | Não há expression obrigatória avaliada em execução para atribuir recurso.                                                                                                                                                       | 9.5   | teste ResourceRules: sem expression é recusado                             |
| 07:07-052 | ausente  | Resource (consulta parametrizada)                                  | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`                                        | Resource não tem consulta parametrizada.                                                                                                                                                                                        | 9.6   | caso: parâmetro calculado de dado da instância                             |
| 07:07-053 | ausente  | Resource (consulta parametrizada: uso dos parâmetros)              | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `TC/domain/model/TaskAssignee.java:17` `public sealed interface TaskAssignee {`                                        | Sem consulta de Resource, não há escolha nem sobreposição de parâmetros.                                                                                                                                                        | 9.6   | teste do access: parâmetro sem mapa ignorado; valor fixo sobrepõe          |
| 07:07-054 | atendido | Resource/Task (implantação)                                        | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | nada                                                                                                                                                                                                                            | 9.3   | teste: publicar aceita Resource com origem; ADR registra a implantação     |
| 07:07-055 | parcial  | Resource (avaliação da consulta)                                   | `TC/domain/model/HumanTask.java:240` `return assignee.admits(caller.person(), caller...`; `TC/domain/model/TaskAssignee.java:86` `return roles.contains(role);`                                   | A resolução é fixa: quem tem o papel (conjunto, conferido a cada pedido) ou uma pessoa; não há consulta de Resource configurável.                                                                                               | 9.6   | teste do worker: consulta devolve um ou vários                             |
| 07:07-056 | ausente  | Resource (consulta com falha)                                      | `RW/adapters/in/engine/EffectViews.java:153` `case CARD_ASSIGNEE -> cardAssignee == null`; `TQ/adapters/in/queue/Dispatches.java:65` `return TaskAssignee.anyone();`                              | Não há consulta de Resource. No caso mais próximo de hoje, o cartão sem responsável, a tarefa fica de qualquer membro com a permissão, e não com conjunto vazio.                                                                | 9.6   | caso: falha vale vazio; e2e: só quem tem tasks:assign vê                   |
| 07:07-057 | ausente  | ResourceParameterBinding                                           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Não há o elemento ResourceParameterBinding.                                                                                                                                                                                     | 9.6   | teste: binding com id na ida e volta                                       |
| 07:07-058 | ausente  | ResourceParameterBinding.parameterRef                              | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Não há parameterRef para ResourceParameter.                                                                                                                                                                                     | 9.6   | teste ResourceRules: parameterRef inexistente é recusado                   |
| 07:07-059 | ausente  | ResourceParameterBinding.expression                                | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Não há expression de binding de parâmetro.                                                                                                                                                                                      | 9.6   | caso: expression do binding avaliada na ativação                           |
| 07:07-060 | parcial  | Performer                                                          | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Só pessoa ou papel do workspace, e só em atividades de pessoa; sem grupo, posição ou organização.                                                                                                                               | 9.4   | e2e: Performer como pessoa, grupo, cargo, unidade e o espaço               |
| 07:07-061 | parcial  | Performer (herança)                                                | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Não há elemento Performer com a herança de BaseElement (id, documentação); o responsável é um par kind e id no nó.                                                                                                              | 9.4   | teste: id e documentation do Performer                                     |
| 07:07-123 | atendido | UserTask                                                           | `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`; `PG/NodeTypes.java:149` `return attended(NodeKind.APPROVAL, OutputMode....`                                          | nada                                                                                                                                                                                                                            | 9.1   | e2e process-tasks: tarefa aberta, listada e concluída                      |
| 07:07-139 | parcial  | Task com envolvimento humano (ManualTask, UserTask)                | `PG/NodeKind.java:12` `HUMAN_TASK("human-task", "Tarefa humana"),`; `PG/NodeKind.java:13` `APPROVAL("approval", "Aprovação"),`                                                                    | Há User Task (Tarefa humana e Aprovação); não há Manual Task.                                                                                                                                                                   | 9.9   | e2e: Manual Task e User Task com responsáveis                              |
| 07:07-140 | atendido | UserTask (execução e gestão)                                       | `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`; `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`                                          | nada                                                                                                                                                                                                                            | 9.1   | caso 07:07-140 (existe) e e2e process-tasks                                |
| 07:07-145 | atendido | UserTask                                                           | `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`; `TC/domain/model/TaskState.java:15` `DECIDED("decided"),`                                                            | nada                                                                                                                                                                                                                            | 9.1   | testes do task-core: abrir, assumir e decidir                              |
| 07:07-146 | atendido | UserTask (ciclo de vida)                                           | `TC/domain/model/TaskState.java:13` `OPEN("open"),`; `TC/domain/model/TaskState.java:15` `DECIDED("decided"),`                                                                                    | nada                                                                                                                                                                                                                            | 9.1   | testes do ciclo de vida e do state no task-core                            |
| 07:07-147 | ausente  | UserTask (tecnologias de implementação)                            | `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`; `PG/NodeField.java:15` `public enum NodeField {`                                                                     | Não há implementation nem escolha de tecnologia (WS-HumanTask ou outra).                                                                                                                                                        | 9.8   | teste de validação: valores aceitos e URI recusado                         |
| 07:07-148 | ausente  | UserTask (extensão de atributos)                                   | `PG/NodeField.java:27` `INSTRUCTIONS("instructions", FieldType.LONG_TE...`; `PG/NodeField.java:29` `EXPECTED_RESULT("expectedResult", FieldType.TE...`                                            | A plataforma estende a User Task com instructions, expectedResult e dueIn, com nomes próprios, e não os do WS-HumanTask. Além disso, instructions e expectedResult não chegam à tarefa: o worker não os despacha.               | 9.8   | e2e: subject e description com parâmetro na tarefa                         |
| 07:07-149 | parcial  | UserTask (herança)                                                 | `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`; `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`                                          | A User Task tem os atributos de atividade do catálogo e os campos do formulário; sem implementation e sem renderings.                                                                                                           | 9.8   | teste: userTask leva implementation e renderings                           |
| 07:07-150 | ausente  | UserTask.implementation                                            | `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`; `PG/NodeField.java:15` `public enum NodeField {`                                                                     | Não há o atributo implementation com padrão ##unspecified.                                                                                                                                                                      | 9.8   | teste: padrão ##unspecified                                                |
| 07:07-151 | parcial  | UserTask.renderings                                                | `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`; `RW/adapters/in/engine/EffectViews.java:228` `exceptions, fieldsOf(open.fields()), open.init...`                      | Há um único formulário (campos a preencher), sem Rendering nem extensão para atributos de renderização.                                                                                                                         | 9.8   | e2e: duas apresentações (pt-BR e en)                                       |
| 07:07-152 | parcial  | UserTask (atributos de instância herdados)                         | `TC/domain/model/TaskClaim.java:7` `public record TaskClaim(PersonId person, Insta...`; `apps/backend/task/openapi/openapi.yaml:99` `claimedAt:`                                                  | A tarefa guarda quem assumiu e quando; faltam taskPriority, o estado de Activity da especificação (o task tem estados próprios) e a leitura desses atributos por expressões.                                                    | 9.5   | caso: expressão lê atividades.<chave>.state                                |
| 07:07-153 | parcial  | UserTask instância: actualOwner                                    | `TC/domain/model/TaskClaim.java:7` `public record TaskClaim(PersonId person, Insta...`; `TC/domain/model/HumanTask.java:270` `TaskClaim made = new TaskClaim(person, by.at()...`                  | O dono efetivo é gravado no claim e devolvido pela API do task, e o run registra quem decidiu; as expressões só leem os campos, a saída e o parecer da etapa.                                                                   | 9.5   | caso: decisão depois da tarefa lê atividades.<chave>.actualOwner           |
| 07:07-154 | ausente  | UserTask instância: taskPriority                                   | `TC/domain/model/HumanTask.java:47` `Optional<TaskClaim> claim, Optional<Instant> d...`; `PG/NodeField.java:15` `public enum NodeField {`                                                         | Não há prioridade de tarefa.                                                                                                                                                                                                    | 9.8   | e2e: prioridade do desenho, alteração e selo na caixa                      |
| 07:07-155 | parcial  | Rendering                                                          | `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`; `PG/StepField.java:29` `public record StepField(String id, String labe...`                                            | Há um formulário fixo por campos; não há elemento Rendering extensível.                                                                                                                                                         | 9.8   | e2e: a tela desenha a apresentação                                         |
| 07:07-156 | parcial  | Rendering (cardinalidade)                                          | `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`; `PG/NodeTypes.java:142` `ASSIGNEE, OPTIONAL, INSTRUCTIONS, OPTIONAL, EX...`                                           | O formulário é opcional, mas não há um ou mais métodos de renderização.                                                                                                                                                         | 9.8   | teste: nenhuma, uma e duas renderings                                      |
| 07:07-158 | ausente  | Rendering (ponto de extensão e idiomas)                            | `PG/NodeField.java:15` `public enum NodeField {`; `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`                                                                      | Não há ponto de extensão de renderização.                                                                                                                                                                                       | 9.8   | teste: idioma e tipo desconhecido guardados                                |
| 07:07-159 | parcial  | Rendering (conteúdo)                                               | `PG/NodeField.java:76` `FIELDS("fields", FieldType.STEP_FIELDS, "Campo...`; `PG/StepField.java:40` `public static final Set<String> TYPES = Set.of...`                                            | O conteúdo livre permitido só existe como lista de campos; não há elemento Rendering.                                                                                                                                           | 9.8   | teste: conteúdo desconhecido preservado                                    |
| 07:07-160 | parcial  | HumanPerformer e PotentialOwner (papéis humanos)                   | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `FE/properties/assignee-field.tsx:23` `{ value: 'person', label: 'Uma pessoa do espaç...`                              | Pessoa ou papel num campo único; não há Performer, HumanPerformer e PotentialOwner como papéis distintos.                                                                                                                       | 9.4   | e2e: os três papéis distintos na tela e na tarefa                          |
| 07:07-161 | parcial  | HumanPerformer (herança)                                           | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Não há elemento HumanPerformer com os atributos de ResourceRole (referência, expressão, parâmetros).                                                                                                                            | 9.6   | teste: HumanPerformer com referência, expressão e parâmetros               |
| 07:07-162 | parcial  | PotentialOwner                                                     | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `TC/domain/model/TaskAssignee.java:86` `return roles.contains(role);`                                                  | Quem tem o papel assume e trabalha na tarefa, mas não existe o elemento PotentialOwner: o responsável é único, sem como combinar várias pessoas ou papéis como donos potenciais nem distingui-los de um responsável direto.     | 9.4   | e2e: dois PotentialOwner; ambos veem e um assume                           |
| 07:07-163 | atendido | PotentialOwner (claim)                                             | `TC/domain/model/HumanTask.java:257` `public Change<HumanTask> claim(Caller caller,...`; `TC/domain/model/HumanTask.java:270` `TaskClaim made = new TaskClaim(person, by.at()...`                 | nada                                                                                                                                                                                                                            | 9.2   | teste do task-core: candidato de grupo assume; e2e de assumir              |
| 07:07-164 | atendido | Exemplo: Process "Buyer" com duas UserTasks                        | `PG/NodeTypes.java:149` `return attended(NodeKind.APPROVAL, OutputMode....`; `PG/NodeTypes.java:140` `return attended(NodeKind.HUMAN_TASK, OutputMod...`                                          | nada                                                                                                                                                                                                                            | 9.4   | e2e: processo Buyer com Approve Order e Review Order                       |
| 07:07-166 | ausente  | Exemplo: Resource com resourceParameter                            | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`                                                                                                                         | Resource com resourceParameter (id, isRequired, name, type), como no exemplo (buyerName obrigatório, region opcional).                                                                                                          | 9.3   | caso com buyerName obrigatório e region opcional                           |
| 07:07-167 | parcial  | Exemplo: PotentialOwner com resourceRef e resourceParameterBinding | `PG/Assignee.java:17` `public record Assignee(String kind, String id)...`; `PG/StepAssignee.java:23` `ROLE("role"),`                                                                              | Há o dono potencial por papel; faltam resourceRef para Resource, resourceParameterBinding e a expressão sobre os dados de entrada. As expressões da plataforma são CEL (raízes etapas e entrada), e o exemplo usa XPath.        | 9.6   | caso: região e comprador lidos da entrada ligados aos parâmetros           |
| 07:07-239 | atendido | UserTask (execução)                                                | `RW/adapters/in/engine/EffectViews.java:54` `return new EffectView.StepOpened(open.token(),...`; `RW/adapters/in/engine/EffectViews.java:149` `case ROLE -> new AssigneeView(TaskAssignee.Kin...` | nada                                                                                                                                                                                                                            | 9.2   | caso 07:07-239 (existe) e e2e: tarefa indicada a um grupo                  |
