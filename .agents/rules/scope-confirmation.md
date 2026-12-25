# Escopo confirmado antes do plano, uma milestone por recurso

Definição do mantenedor (24/12/2026): o escopo de uma entrega é confirmado com ele antes do plano, nada é suposto, o recurso inteiro tem uma milestone só e a entrega só termina com cada item do pedido provado.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## Escopo e fontes

- **OBRIGATÓRIO**: o escopo de uma entrega é confirmado com o mantenedor, elemento a elemento, a partir de fonte conferida (especificação, documentação oficial ou código), antes do plano e da issue.
- **OBRIGATÓRIO**: nada deduzido, suposto ou pressuposto. Fato se confere com ferramenta e leva a fonte; o que só o mantenedor define se pergunta; informação negada numa fonte se busca em outra, sem contornar o bloqueio.
- **OBRIGATÓRIO**: nada começa (plano, issue ou código) sem todas as informações necessárias.
- Uma meta geral ("adote as recomendações", "siga sem interromper") vale para as escolhas do caminho (rule [`decision-report`](./decision-report.md)). Ela não confirma o escopo: o escopo precisa da resposta do mantenedor à lista de elementos.
- [O QUE FAZER]: listar cada elemento do escopo com a fonte dele, perguntar o que entra e esperar a resposta. Termo aberto do pedido (como "inspirado em") vira pergunta, com as leituras possíveis.
- [PROIBIÇÃO]: escolher sozinho a leitura mais estreita de um termo aberto, completar uma lacuna de memória ou contornar uma permissão, um hook ou um login para obter a informação.
- [MOTIVO]: em 24/12/2026, a entrega 13 foi pedida como um catálogo de nós "com recursos inspirados em BPMN". O plano recomendou só a notação visual, a recomendação foi adotada por uma meta geral, sem confirmação elemento a elemento, e a entrega foi planejada e fechada assim. O pedido era a paleta BPMN completa e executável, e a entrega precisou ser reaberta.

## Uma milestone por recurso, uma entrega por vez

- **OBRIGATÓRIO**: o recurso inteiro tem uma milestone só, com a issue da entrega e as partes como sub-issues dela, na mesma milestone.
- **OBRIGATÓRIO**: uma entrega por vez: a seguinte começa depois que a aberta é concluída.
- [O QUE FAZER]: abrir a issue de cada parte com `--parent` e com a milestone da issue da entrega.
- [PROIBIÇÃO]: criar milestone por parte, por família ou por issue, e abrir uma entrega enquanto outra está aberta.
- [MOTIVO]: em 22/12/2026, os formulários dinâmicos ganharam cinco milestones, uma por fatia; em 24/12/2026, o catálogo BPMN ganhou várias, por parte e por família. Nas duas vezes o mantenedor precisou mandar desfazer.

A milestone de tema (título sem número), descrita na rule [`github-tracking`](./github-tracking.md), não é de entrega e fica fora desta conta.

## Nenhuma issue nova durante a entrega

Definição do mantenedor (25/12/2026): "proibido abrir novas issues; tudo novo que descobrir deve ser feito imediatamente; ater-se somente ao que está aberto".

- **OBRIGATÓRIO**: com a entrega em andamento, o trabalho é o das issues que já estão abertas. O que for descoberto pelo caminho (defeito, achado da esteira, pendência, o que o escopo confirmado pede e ficou de fora) é feito na hora, na branch e no PR do trabalho aberto, e fica no relatório de decisões.
- [O QUE FAZER]: corrigir o achado no pacote em andamento e fechar as issues abertas, uma a uma, pelo PR.
- [PROIBIÇÃO]: abrir issue nova (de fatia, de defeito, de achado ou de pendência), adiar o achado para uma lista do fim da entrega, e preparar a issue de um pacote antes de o anterior entrar na `main`.
- **Exceção única** (definição do mantenedor, 25/12/2026, 15:26): "não deve criar mais issue salvo necessidade extrema caso comprometa a vida do projeto". Fora disso, nenhuma.
- **MOTIVO**: em 25/12/2026, a milestone da entrega 13 tinha 71 issues abertas e 15 fechadas. Em 14 horas foram criadas 11 e fechadas 7: duas nasceram antes da hora, para o pacote seguinte, e uma, de um achado da esteira, enquanto três esperavam um PR vermelho. A contagem subia a cada entrega, e o mantenedor já tinha alertado.

## Entrega concluída só com prova

- **OBRIGATÓRIO**: a entrega só é dada por concluída com cada item do pedido provado: o teste, a esteira verde ([`local-ci-first`](./local-ci-first.md)) e, no que uma pessoa opera, a tela ([`frontend-delivery`](./frontend-delivery.md)).
- [O QUE FAZER]: antes de fechar a issue e a milestone, percorrer o escopo confirmado item a item e apontar a prova de cada um.
- [PROIBIÇÃO]: dar por concluída a entrega com item sem prova, ou trocar um item por uma versão menor sem o aval do mantenedor.
- [MOTIVO]: em 24/12/2026, a entrega 13 foi fechada só com a notação visual. Teste e esteira verdes não provam o item que ficou fora do que se construiu.

## Como aplicar

1. **Antes do plano e da issue**: levantar os elementos na fonte (a especificação, quando houver norma), apresentar a lista ao mantenedor e confirmar o que entra.
2. **Registro**: a confirmação e a fonte vão para o relatório de decisões da entrega (rule [`decision-report`](./decision-report.md)).
3. **Issues**: pelo `issue-create.mjs`, que recusa, sem criar nada, a sub-issue em milestone diferente da mãe e a issue numa milestone de entrega enquanto outra entrega tem issue aberta. Ele não vê a criação da milestone, feita fora dele, nem a parte posta numa milestone sem número e sem `--parent`: isso é conferido por quem abre.
4. **Antes de concluir**: a prova de cada item fica registrada na issue ou no relatório.
