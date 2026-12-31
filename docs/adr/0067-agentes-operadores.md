# ADR 0067: Agentes operadores

- **Status**: Aceito
- **Data**: 2026-12-31

## Contexto

Uma tarefa humana do processo hoje só pode ficar com uma pessoa. A empresa quer entregar algumas delas a um agente identificado, que usa um modelo de linguagem, e saber quem produziu cada resultado. O primeiro caso é a triagem da finalidade numa solicitação de compra: o agente lê a justificativa e propõe a finalidade, com o trecho em que se apoiou. A aprovação financeira continua sendo de uma pessoa.

O que já existe e restringe a escolha:

- O `access` só conhece pessoas: o vínculo com o espaço exige um papel, e a resolução do diretório define os candidatos de uma tarefa ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md), [ADR 0058](./0058-responsaveis-como-grupos-regras-e-delegacao.md)).
- A posse da tarefa guarda uma pessoa e um horário, e todo autor que não é o sistema é lido como pessoa no `task`, no `run`, no `board` e no `integration`.
- Um serviço consulta outro para ler e opera outro só por mensagem ([ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)).
- A porta de inferência e os adaptadores da OpenAI e da Anthropic, em cima do LangChain4j, já são uma lib do repositório ([ADR 0065](./0065-operacao-assistida-e-porta-de-inferencia.md)).

## Decisão

**A arquitetura de execução não muda.** A etapa do agente é uma tarefa humana do processo. O `run` e o Temporal a abrem e recebem a decisão como hoje, e o `activity-worker` não participa. O agente entra pela posse da tarefa, no `task`.

- **Quatro donos.** O `access` guarda a identidade do agente. O catálogo guarda o perfil versionado. O `process` guarda a política da etapa, fixada na publicação. O `task` guarda a concessão de cada posse.
- **A autoridade é a interseção** do perfil, do recorte do cadastro, da política da etapa, da concessão ativa e do estado da tarefa. Sem confirmação da autorização, o agente não trabalha, e a tarefa volta a pessoas.
- **Identidade, no `access`.** O agente pertence a um espaço e tem identificador, nome único nele, situação, supervisora, perfil com a versão, fornecedor do modelo e o recorte de dados e ações. Ele não é membro: não tem papel, permissão, senha nem e-mail, e não entra na resolução do diretório, para nunca virar candidato de tarefa de pessoa. Quem administra o espaço (`workspace:manage`) o cadastra; qualquer membro o vê.
- **A supervisora é membro ativo do espaço.** Remover do espaço quem supervisiona um agente é recusado até outra pessoa assumir. Desativar a conta continua possível a qualquer momento, por segurança: o agente sem supervisora ativa não recebe tarefa nova.
- **Perfil, em `packages/contracts/agent-profiles`.** Uma entrada imutável por versão, como no catálogo de atividades ([ADR 0044](./0044-catalogo-de-atividades-e-actions.md)): o objetivo, as instruções, os dados que lê e escreve, por nome lógico, e as ações (contribuir, pedir revisão e concluir). A checagem do projeto recusa mudar uma versão publicada. O cadastro guarda a versão escolhida, e versão nova não muda o agente que já existe.
- **O recorte do cadastro só restringe.** A administradora escolhe, entre os dados e as ações do perfil, os que valem para aquele agente. A política da etapa liga cada dado lógico a um campo do processo. Assim o `access` não precisa conhecer campo de processo nem consultar o `process`.
- **Política, na etapa.** Agentes habilitados pelo nome, modo (supervisionado ou autonomia delimitada), campos lidos e escritos, ações e a equipe de retorno, que está entre os candidatos da etapa. Só entram campos de texto, número, data, escolha e marcação. Etapa sem política continua só de pessoas, e aprovação, escolha de saída e chamada externa nunca são do agente. A versão com política usa uma semântica nova do desenho, e a de antes não muda.
- **Concessão, no `task`.** Encaminhar troca o titular, aumenta a geração da posse, registra a concessão com validade e grava o pedido de trabalho na outbox, numa gravação só. A posse de antes é lida como de pessoa.
- **Três números, três problemas.** A revisão dos dados diz o que o agente usou. A geração diz a qual posse o resultado pertence. A revisão da tarefa protege a gravação disputada. O resultado que não confere com a concessão original é recusado, sem ser promovido para a posse nova.
- **A pessoa sempre pode retomar.** Reassume quem responde pela tarefa, e fica com ela. A supervisora que não responde por ela interrompe o agente, e a tarefa volta livre à equipe: supervisionar não dá poder de decidir. Quem distribui tarefas (`tasks:assign`) pode reatribuí-la. A conclusão do cartão filho também é uma retomada. Todas invalidam a concessão na mesma gravação.
- **Executor fora do motor.** O `agent-worker` é um consumidor de fila em Java com Quarkus, com credencial própria. Lê no `task` só os dados da concessão, chama o modelo pela lib de inferência e responde por mensagem, numa fila em que só ele escreve. O `task` confere origem, concessão, geração, revisão dos dados, prazo e a citação literal na fonte.
- **Autoria tipada.** Pessoa, agente e sistema são tipos diferentes nos eventos, no histórico e na tela. Os leitores aprendem o tipo novo antes de qualquer serviço o produzir.
- **Suspensão confirmada.** O `access` publica a suspensão, o `task` bloqueia o agente e devolve as tarefas dele, e confirma por mensagem. Até a confirmação, a tela mostra a suspensão em andamento. O bloqueio é conferido na transação da conclusão.
- **Chave por espaço.** `agent_operators`, desligada por padrão, no `access`: a identidade do agente mora ali, e quem precisa da chave já consulta o `access`, sem criar ciclo. O servidor a confere no cadastro, na publicação, no encaminhamento e no executor.

Alternativas que ficaram de fora:

- Agente como membro com papel: herdaria permissões de pessoa e apareceria entre os candidatos das tarefas.
- Atividade automática do processo: o agente não dividiria a mesma tarefa com pessoas, e a retomada no meio do trabalho não existiria.
- Campos do processo digitados no cadastro: não há como conferi-los no `access`, e o agente serviria a um processo só.
- Supervisora sem equipe ficar com a tarefa e decidir: supervisionar um agente passaria a dar poder de decisão em qualquer etapa.
- Suspender o agente quando a supervisora sai: interromperia trabalho sem pedido de ninguém.
- Executor em Go, como conector: a porta de inferência e o LangChain4j estão em Java.
- Chave no `assistance`, junto da operação assistida: o `access` e o `task` passariam a depender de um serviço que já os consulta.

## Consequências

- **Ganhos**: a mesma etapa atende pessoas e agentes; cada resultado tem autor; a tarefa volta a uma pessoa a qualquer momento; o processo publicado diz o máximo que o agente pode fazer.
- **Custos e riscos**: mais um consumidor e duas filas, a do executor e a de entrada do `access`; os serviços entram em ordem (`task`, `run`, `process` e painel), porque um `run` antigo abriria a tarefa sem a política, em silêncio; a citação literal prova a origem do texto, e não que a interpretação está certa, o que fica para a avaliação e o modo supervisionado.
- **Gatilho de revisão**: distribuição automática de tarefas a agentes, agente com ferramentas ou em várias etapas, ou perfil que precise de anexo.
