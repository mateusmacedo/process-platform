# ADR 0047: Automações configuráveis no quadro

- **Status**: Aceito
- **Data**: 2026-12-17

## Contexto

O quadro reage a fatos com três regras fixas no código: o pai acompanha os filhos ([ADR 0037](./0037-modelo-de-dominio-do-board.md), no `board-consumer`), o fim do processo move o cartão (no `board-consumer`, pelo `run.closed.v1` que chega à `board-inbox`) e a herança do filho na criação (no comando que cria o cartão, de forma síncrona). Quem usa o quadro não liga, desliga nem ajusta essas reações, e nenhuma outra reação pode ser escrita sem mudar código. O ADR 0037 já marcava "reações configuráveis por quem usa o quadro" como gatilho de revisão.

Falta também reagir a um fato sem esperar nada: mover um cartão, atribuí-lo ou etiquetá-lo quando algo acontece. O que espera (um prazo, um evento, uma pessoa) é processo, e o ADR 0040 mantém o Temporal só no `run-worker`, sem agendas no quadro.

O repositório ainda não tem o contexto `automation`. Hoje o `RunTrigger` tem os valores `column` e `manual`, e o `board` não depende da porta `ExpressionEngine` nem da lib `process-cel`. Esta decisão vale desde 17/12/2026, e a implementação chega ao código depois dela.

## Decisão

- **Dono**: o contexto `automation` fica dentro do `board`, com o domínio no `board-core`, as rotas de configuração na API do `board` e a execução no `board-consumer`. Um serviço próprio precisaria de regra no barramento para os `card.*`, de uma consulta ao `board` para avaliar a condição e de dois saltos por ação, de cerca de 1 s no Floci ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).
- **Escopo**: a automação pertence a um quadro. O modelo guarda esse escopo, e as ações citam colunas e tipos do quadro. Escopo por workspace fica para depois. Salvar exige `boards:update`.
- **Gatilho**: um fato do cartão (`card.*`), lido pelo stream do `board-consumer`, ou um evento de integração que chega à `board-inbox` (como `task.decided.v1` e `run.closed.v1`), identificado por nome e versão. Também há o gatilho de agenda, descrito abaixo.
- **Condição**: expressão CEL pela porta `ExpressionEngine`, que hoje mora em `packages/process-graph`, com a implementação em `packages/process-cel`, como no ADR 0019. O `board` passa a depender dessas duas peças. Filtros declarativos ficaram de fora porque perdem expressividade e criam um segundo modelo de condição.
- **Ações**: casos de uso do próprio `board`, pelo mesmo caminho de uma pessoa: mover, atribuir, alterar campo e etiquetar.
- **Iniciar processo**: é um caso de uso irmão do `StartCardRun`, com `RunTrigger.automation`. Ele reserva o cartão na mesma transação e grava o `run.start-requested.v1`. Se o cartão já tem execução ativa, a ação vira resultado `skipped`, em vez do `409 card_has_active_run` que o início manual devolve. Salvar uma automação com essa ação exige também `executions:start` do autor. Reconferir essa permissão pelos grants na hora da execução fica como gatilho de revisão.
- **Automação ou processo**: reação curta, sem espera, é automação. O que espera é processo, e uma automação pode iniciá-lo.
- **Execução**: idempotente pela chave `(automationId, eventId)`. Cada efeito grava o ator `system`, a origem, o `automationId` e o `causationId` igual ao `eventId`. Falha de ação vira resultado da execução, nunca exceção. No stream, o lote continua parando no primeiro registro com falha, como já acontece. A automação e o registro de cada execução ficam na tabela do `board`, e o registro de execução tem TTL, como o item da outbox.
- **Laço**: o envelope carrega a profundidade, com máximo de 5. O `run` a propaga até o `run.closed.v1`, e uma ação de pessoa a zera. Nenhuma automação reage ao próprio efeito. O corte por profundidade fica registrado como `automation_chain_limit`. Um efeito de automação pode disparar outra automação: a alternativa de proibir esse encadeamento foi descartada, porque perde os encadeamentos legítimos.
- **Agendas**: uma varredura por minuto no `board-consumer` lê um índice esparso por `nextFireAt`. O disparo é uma escrita condicional que avança `nextFireAt`, com a chave `automationId:instanteAgendado`, o que impede o disparo duplicado. Na primeira versão, só intervalos simples. Ficaram de fora o EventBridge Scheduler por automação, que criaria e apagaria recursos da AWS a cada automação e cuja prova no Floci cobriu só alvo Lambda, e o Temporal Schedules, porque o Temporal é só do `run-worker` ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)).
- **Reações fixas viram modelos**: `parentFollowsChildren`, `processEndMovesCard` e `childInherits` passam a ser modelos de automação. A herança do filho deixa de ser síncrona na criação e passa a ser assíncrona, depois do evento. As barreiras `parentWaitsChildren`, `doneWaitsProcess` e `doneWaitsBlockers` continuam como política do movimento, porque uma automação assíncrona não impede um movimento já gravado. Não há migrador: os dados locais são recriados.

Alternativas que ficaram de fora:

- Serviço `automation` separado: exige regra no barramento para os `card.*`, consulta ao `board` para avaliar a condição e dois saltos por ação.
- Filtros declarativos no lugar de CEL: perdem expressividade e criam um segundo modelo de condição.
- Plataformas de automação embutidas (n8n, Windmill, Activepieces): ficariam fora do dono dos dados e da outbox do `board`, com execução e armazenamento próprios. As licenças não foram conferidas nesta decisão, e não há pesquisa registrada em `docs/` sobre elas.

## Consequências

- **Ganhos**: o usuário do quadro configura reações sem código. As reações usam a mesma idempotência e a mesma causa rastreável (`causationId`) que as reações fixas de hoje, e as regras fixas deixam de ser código.
- **Custos e riscos**: o `board-consumer` ganha a varredura de agendas e a execução de ações, e o `board` passa a depender de `process-graph` e `process-cel`. O `board` cresce, e isso é o custo aceito no lugar do serviço separado. A herança do filho passa a acontecer depois do evento, então o filho pode nascer por um instante sem o responsável e as etiquetas do pai, e os testes que liam isso no mesmo comando mudam. As barreiras continuam no comando de mover, e por isso não há reação que as contorne.
- **Gatilho de revisão**: a reconferência de `executions:start` pelos grants na execução; um quadro com automações em lote que torne a disputa de tentativas frequente, como no ADR 0037; uma agenda que precise de precisão abaixo de um minuto ou de intervalos que o índice não suporte; uma automação que precise de consulta a outro serviço; e o escopo por workspace.

## Adendo de 17/12/2026: agenda com coluna de origem

Este adendo detalha a agenda da decisão acima; o que ele não cita segue como está.

- **Gatilho**: a agenda guarda um intervalo simples (de 1 minuto a 31 dias) e a coluna de origem. A cada disparo, a varredura leva as ações a cada cartão dessa coluna, como evento sintético de agenda: o cartão do evento é o cartão da coluna, a profundidade do evento é 0 e o efeito sai com profundidade 1, com ator `system`.
- **Chave do recibo**: `automationId:instanteAgendado:cardId`. Ela inclui o cartão, para que cada cartão tenha o seu registro de execução no mesmo instante, e a escrita condicional do avanço continua decidindo uma vez entre consumidores concorrentes. A condição CEL enxerga `entrada.evento` com o instante agendado e `entrada.cartao`.
- **Teto de 50 cartões por disparo**: a varredura lê até 50 cartões pela posição. O excedente fica de fora daquele disparo, e o resultado do disparo registra que a leitura foi truncada. O excedente é visto no disparo seguinte, quando os primeiros já saíram da coluna ou já têm execução gravada.
- **Índice `gsi6` esparso**: a partição é constante, `SCHEDULE`, e a ordenação é o próximo disparo. Só as agendas ligadas têm o atributo, então o índice guarda só elas. A varredura lê as vencidas com uma consulta por intervalo nessa partição.
- **Risco e gatilho de revisão**: com uma partição constante, todas as agendas de todos os quadros caem na mesma partição do índice. Com milhares de agendas, a varredura de um minuto passa a disputar a mesma partição, e a revisão é particionar o índice por hora (por exemplo, `SCHEDULE#<hora>`), com a varredura lendo a hora anterior e a atual.
- **Avanço sem fato de pessoa**: o disparo não grava fato de pessoa. Quem decide o avanço é a escrita condicional, e a automação desligada ou removida entre a leitura e o avanço não dispara, porque desligar a agenda tira o atributo do índice e a escrita condicional falha.
- **Relógio atrasado**: o próximo disparo cai na grade de `criação + k × intervalo`, no primeiro ponto estritamente depois do instante da varredura. Os disparos perdidos não se acumulam.

## Adendo de 17/12/2026: entrada da condição, modelos e gatilho de arquivamento

Este adendo detalha a entrada da condição e os modelos de automação; o que ele não cita segue como está.

- **Entrada da condição**: a condição enxerga `entrada.evento` e `entrada.cartao`, montados pela mesma classe do núcleo (`AutomationEntry`) na execução e no teste a seco. Toda chave existe em toda entrada. Quando o dado não se aplica, a chave vai com o neutro do tipo: texto vazio para `instante`, `causa`, `id`, `titulo`, `coluna`, `responsavel`, `prazo` e `pai`; zero para `irmaos.total` e `irmaos.concluidos`; lista vazia para `etiquetas`; mapa vazio para `campos`.
- **Variáveis**: `entrada.evento` traz `tipo`, `versao`, `instante` (só na agenda) e `causa` (só no `run.closed`, com valores como `completed`). `entrada.cartao` traz `id`, `titulo`, `coluna`, `responsavel`, `prazo`, `etiquetas`, `campos`, `pai`, `irmaos.total` e `irmaos.concluidos`. `irmaos.total` conta o próprio cartão e não conta os arquivados, e é zero sem pai. `irmaos.concluidos` conta os irmãos na coluna de conclusão do quadro.
- **Campos como texto**: `campos` chega como texto nos dois caminhos: texto como está, número sem zeros à direita e sim ou não como `true` ou `false`.
- **Os quatro modelos**:
  - `parentFollowsChildren`: gatilho `card.moved`; condição de pai com todos os filhos na conclusão; ação move o pai para a conclusão.
  - `parentFollowsArchivedChildren`: gatilho `card.archived`; a mesma condição e a mesma ação, para o último filho pendente que sai por arquivamento.
  - `processEndMovesCard`: gatilho `run.closed`; condição `causa == "completed"`; ação move o cartão para a conclusão.
  - `childInherits`: gatilho `card.created`; condição de pai; ação dá ao filho o responsável e as etiquetas do pai.
- **Gatilho `card.archived`**: o arquivamento do cartão é gatilho de automação (`card.archived.v1`), lido do stream do próprio `board`. Não há esquema novo no barramento.
- **Movimento na mesma coluna não dispara**: o gatilho `card.moved` só roda quando a coluna de origem é diferente da de destino. Reordenar o cartão dentro da coluna não roda automação.
- **Cartão ou pai arquivado**: a ação sobre cartão arquivado, ou sobre pai arquivado, resulta em `ignorada` (`IGNORED`), e não em falha.
- **Limite da paridade**: a entrada sai do mesmo código no teste a seco e na execução, mas o corpo atual do teste a seco não traz `titulo` nem as contagens de irmãos. Nesse caminho, essas chaves ficam com o neutro até o corpo passar a trazê-las. A mudança de contrato que levaria esses campos ao corpo ainda não foi decidida.

## Adendo de 17/12/2026: um modelo por nível e os campos do teste a seco

Este adendo detalha a subida de hierarquia e o corpo do teste a seco; o que ele não cita segue como está. Ele substitui o item "Limite da paridade" do adendo anterior: os campos de contexto que faltavam no corpo passam a ser aceitos.

- **Um modelo por nível, porque a automação não reage ao próprio efeito**: o efeito de `parentFollowsChildren` é mover o pai, e o próprio modelo não reage a esse efeito (`SELF_TRIGGERED`). Por isso, um modelo sobe um nível só, e cada nível acima do primeiro exige outra automação do modelo, instalada no quadro. A alternativa de deixar a automação reagir ao efeito que move outro cartão foi descartada: abre laço entre dois cartões em ciclo, e quebra a guarda simples desta decisão.
- **Gatilho de revisão**: um pedido real de hierarquia com mais de dois níveis, em que instalar um modelo por nível se torne incômodo. Nesse caso, reavalia-se a alternativa acima, com o teto de profundidade de 5 e um teste de laço.
- **Campos novos do corpo do teste a seco**: no cartão de exemplo, `title`, `siblingsTotal` e `siblingsDone`; no evento de exemplo, `instant` e `cause`. Todos são opcionais e neutros quando ausentes. Os nomes JSON seguem o corpo do módulo, em inglês; as chaves da condição seguem em português (`titulo`, `irmaos.total`, `irmaos.concluidos`, `instante` e `causa`), e a tradução é a da montagem `AutomationEntry`, a mesma da execução.
- **Validação**: `instant` precisa ser ISO-8601 em UTC, como `2026-12-17T12:00:00Z`; fora disso, `400 invalid_input`. Contagens negativas e `siblingsDone` maior que `siblingsTotal` também recebem `400 invalid_input`.
- **Números nos campos**: o corpo leva o texto do campo, e o número precisa vir sem zeros à direita, como a execução grava. O corpo não consulta o tipo do campo, então um texto que parece número é tratado como texto.
