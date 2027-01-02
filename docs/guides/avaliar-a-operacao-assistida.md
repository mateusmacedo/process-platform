# Avaliar a operação assistida

Guia para pôr pessoas que não participaram do desenvolvimento a usar e avaliar a operação assistida: as sugestões de um modelo de linguagem no painel ([ADR 0065](../adr/0065-operacao-assistida-e-porta-de-inferencia.md)). Vale só para o ambiente local, no Floci, na máquina que roda o ambiente, em `https://localhost:3000` ou, com a borda no ar, em `https://backoffice.localhost:3000`.

Há duas partes: [para quem prepara](#para-quem-prepara) e [para quem usa](#para-quem-usa).

## Para quem prepara

### Antes de decidir

- **Modo de teste ou fornecedor real.** O padrão é `deterministic`: nenhum fornecedor é chamado e o painel mostra **Resposta de teste**. São roteiros fixos. Eles servem para conferir as telas, e não para avaliar a qualidade das sugestões.
- **Avaliar de verdade exige `providers`.** As chamadas são pagas. Leia antes [O que ainda não foi provado](./fornecedor-de-inferencia.md#o-que-ainda-não-foi-provado).
- **Dados.** O texto da pessoa e partes do processo vão ao fornecedor. Use dado inventado. Antes de usar dado real, leia [O que fica com o fornecedor](./fornecedor-de-inferencia.md#o-que-fica-com-o-fornecedor) e tenha a autorização de quem responde pelos dados.

### Do ambiente parado até a tela aberta

Se o ambiente é novo, ou o volume do Floci foi apagado, siga primeiro a [ordem de implantação](./ordem-de-implantacao.md#ambiente-local-floci). Atenção: o primeiro comando dela (`infra-local:reset`) apaga os dados. Os pré-requisitos estão no [setup local](../onboarding/setup-local.md).

Se o ambiente já foi montado e só está parado:

1. Suba o Floci.

   ```bash
   pnpm nx up infra-local
   ```

   Os serviços em container voltam sozinhos. Não é preciso reaplicar nem implantar de novo o que não mudou.

2. Se quiser ver os sinais, suba a [observabilidade](./observabilidade-local.md) agora. Os serviços leem o endereço dos traces na implantação: para ter traces, implante de novo os serviços depois de subir a pilha, como explica [Consultar um trace](./observabilidade-local.md#consultar-um-trace).

   ```bash
   pnpm nx run infra-local-observability:validate-config
   pnpm nx run infra-local-observability:apply
   ```

3. Se o código mudou desde a última vez, implante de novo o que mudou, na [ordem de implantação](./ordem-de-implantacao.md#ambiente-local-floci). O painel sobe compilado, como iria para produção:

   ```bash
   pnpm nx docker:run backoffice
   ```

4. Abra o painel e aceite o certificado autoassinado. O endereço é `https://localhost:3000`. Com a borda no ar, é `https://backoffice.localhost:3000`, e o outro responde 403. A tela de entrada é a `/entrar`.

5. **Aqueça as funções antes de chamar as pessoas.** Na primeira visita, cada função leva de 8 a 17 segundos para partir, e a tela mostra erro de comunicação (502). Abra **Quadro**, **Processos** e **Minhas tarefas**, faça um pedido à operação assistida e repita até tudo responder. Depois disso, a função fica pronta por uma hora sem uso.

### Contas e permissões

- **Quem administra a plataforma.** A conta é criada no `apply` do env `backoffice`, que o `pnpm nx docker:run backoffice` roda. O usuário e a senha fictícia estão em [Usuário local](../../apps/backend/backoffice-bff/README.md#usuário-local). Não é a conta das pessoas que avaliam.
- **Pessoas que avaliam.** Crie-as em **Administração** > **Pessoas**, ou convide pela tela do espaço (**Convidar pessoa**).
- **Primeiro acesso.** O Floci não entrega e-mail. A senha temporária fica em `http://localhost:4566/_aws/ses`. A pessoa entra com ela e o painel pede uma senha nova.
- **Papel.** Dê a cada pessoa um papel com as permissões do que ela vai avaliar. Os nomes abaixo são os da tela de papéis.

| Recurso                         | Permissões                                                                                           |
| ------------------------------- | ---------------------------------------------------------------------------------------------------- |
| Descrever processo              | Ver processos, Criar processos. Para gravar e publicar: Alterar processos e Publicar processos       |
| Mudar o processo aberto         | Ver processos, Alterar processos                                                                     |
| Ajustar e testar uma regra      | Ver processos, Alterar processos                                                                     |
| Explicar o caminho de um cartão | Ver quadros. A explicação usa só o que a pessoa pode ler (Ver execuções, Ver processos, Ver tarefas) |
| Propor ajuste pela explicação   | Alterar processos                                                                                    |
| Ajudar a preencher              | Ver tarefas, Concluir tarefas. Ver quadros é opcional: sem ela, o cartão não entra no pedido         |
| Ligar e desligar no espaço      | Administrar o espaço                                                                                 |

Quem avalia não precisa de **Administrar o espaço**. A pessoa também precisa responder pela tarefa para preenchê-la.

### Chave do fornecedor

Só para o modo `providers`. Quem grava é quem tem a chave, num terminal próprio. O comando pede a chave e não a mostra. Nunca a ponha na linha do comando, em chat ou em arquivo.

| Fornecedor | Segredo no Secrets Manager do Floci                   |
| ---------- | ----------------------------------------------------- |
| OpenAI     | `process-platform/local/assistance/openai-api-key`    |
| Anthropic  | `process-platform/local/assistance/anthropic-api-key` |

```bash
bash apps/backend/assistance/scripts/store-provider-key.sh openai
bash apps/backend/assistance/scripts/store-provider-key.sh anthropic
```

Grave só a do fornecedor que vai usar. Depois, grave modelos, preços e o modo e implante, como em [Ligar](./fornecedor-de-inferencia.md#ligar). Com `providers`, os dois fornecedores precisam de modelo e preços, mesmo que só um tenha chave.

### Ligar no espaço e escolher o fornecedor

1. Entre com **Administrar o espaço**.
2. Abra **Administração** > **Espaços de trabalho** e escolha o espaço. Para separar a avaliação, crie um em **Novo espaço de trabalho**.
3. No cartão **Operação assistida**, marque **Ligar a operação assistida neste espaço**.
4. Em **Fornecedor**, escolha um e clique em **Salvar**. Aparece **Operação assistida atualizada.**

Há um teto de gasto de US$ 10 por espaço e por mês.

Antes de chamar as pessoas, faça um pedido você mesmo. Confira que não aparece **Resposta de teste** e siga [Conferir que ligou](./fornecedor-de-inferencia.md#conferir-que-ligou).

### Desligar

| Objetivo                              | Como                                                                                                          |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| Parar um espaço, na hora              | Desmarque a chave no cartão **Operação assistida** e salve. Com pedido em andamento, confirme em **Desligar** |
| Voltar ao modo de teste, sem custo    | [Desligar](./fornecedor-de-inferencia.md#desligar)                                                            |
| Chave vazada                          | Revogue a chave no console do fornecedor, antes de qualquer outra coisa                                       |
| Parar a observabilidade               | `pnpm nx run infra-local-observability:destroy`                                                               |
| Parar o ambiente, sem apagar os dados | `pnpm nx down infra-local`                                                                                    |

### Ver custo e sinais

- **Custo do espaço.** O cartão **Operação assistida** mostra **Gasto e reservado** no mês. Só aparece para quem tem **Administrar o espaço**. Acima de 80% do teto, ele avisa. O valor vem dos preços configurados, e não da fatura do fornecedor.
- **Grafana.** Abra `https://localhost:8443/grafana/`. O usuário é `admin`. A senha está no segredo `process-platform/local/observability/grafana-admin`.
- **Painel Operação assistida.** Voltas, tempo, tokens, custo e alertas: veja [Medidas e alertas](./fornecedor-de-inferencia.md#medidas-e-alertas). A lista de sinais de cada recurso está no [README do `assistance`](../../apps/backend/assistance/README.md#observabilidade).

### Problemas conhecidos

| O que aparece                                                                                | O que é e o que fazer                                                                                                                                                                                                               |
| -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Não foi possível falar com a operação assistida agora. Tente de novo em instantes.** (502) | O `assistance` não respondeu ao painel em 10 s. É esperado na primeira visita, enquanto a função parte: tente de novo. Se repetir, veja os logs. Em **Explicar caminho**, o texto pode ser **Não foi possível explicar o caminho.** |
| Tarefa do ECS não sobe por falta de endereço na sub-rede                                     | `pnpm nx down infra-local` e `pnpm nx up infra-local`. Veja [subir e parar](../../infra/local/README.md#subir-e-parar)                                                                                                              |
| **A resposta está demorando e o acompanhamento parou.**                                      | Clique em **Tentar de novo**. Se não resolver, veja os logs do `assistance-consumer`                                                                                                                                                |
| **Resposta de teste**                                                                        | O modo é `deterministic`, ou a API não foi implantada depois da troca de modo                                                                                                                                                       |
| **O fornecedor do modelo recusou o pedido.**                                                 | Chave, modelo ou pedido. Veja os [estados da volta](./fornecedor-de-inferencia.md#o-que-cada-estado-da-volta-quer-dizer)                                                                                                            |
| **O fornecedor do modelo está fora do ar.** ou **está limitando os pedidos.**                | Espere. Há um [disjuntor](./fornecedor-de-inferencia.md#o-disjuntor)                                                                                                                                                                |
| **O espaço chegou ao limite de gasto do mês com a operação assistida.**                      | O teto foi atingido                                                                                                                                                                                                                 |
| Aviso de certificado no navegador                                                            | O certificado local é autoassinado. Aceite a exceção                                                                                                                                                                                |
| `https://localhost:3000` responde 403                                                        | A borda está no ar. Veja o [setup local](../onboarding/setup-local.md#4-rodar-o-painel)                                                                                                                                             |
| Pedidos parados na fila                                                                      | Veja o [runbook das DLQs](../runbooks/dlq-da-operacao-assistida.md)                                                                                                                                                                 |

## Para quem usa

A operação assistida sugere. Quem decide e grava é você. Ela pode errar: leia tudo antes de aceitar.

Os botões só aparecem com a operação assistida ligada no espaço e com a sua permissão. Se um botão não aparece, avise quem preparou o ambiente. Escreva só dados inventados.

Ao descrever um processo ou ajustar uma regra, aparecem as etapas enquanto a sugestão é montada, como **Na fila**, **Montando a sugestão** e **Conferindo a sugestão**. Nesses dois casos você pode **Pausar** e **Retomar** a exibição, **Parar e ficar com o que existe** ou **Cancelar pedido**. Às vezes vem uma pergunta: escolha uma opção, ou escreva em **Outra resposta** e clique em **Responder**.

### Descrever um processo

**Onde.** Menu **Processos** > **Editor**, botão **Descrever processo**.

**O que fazer.**

1. Dê um nome e clique em **Criar rascunho e descrever**.
2. Em **Descrição do processo**, conte o processo com suas palavras: quem faz o quê, o que se preenche, quando vai para um lado ou para outro, e os prazos.
3. Clique em **Gerar proposta** e responda às perguntas.
4. Revise. Em itens que não vieram do seu texto, escolha **Manter** ou **Tirar**. Escolha os responsáveis, ou use o botão **Confirmar** com o nome sugerido.
5. Clique em **Aplicar ao rascunho**, ou em **Descartar**. **Continuar à mão** abandona o pedido.

**O que esperar.** O desenho aparece aos poucos, ao lado do pedido. **Aplicar ao rascunho** só libera com a proposta completa. Se aparecer **O rascunho mudou. A proposta foi descartada.**, peça de novo.

**O que não faz.** Não publica o processo: aplicar só altera o rascunho. A publicação fica barrada enquanto faltar escolher um responsável.

### Mudar o processo aberto

**Onde.** Menu **Processos** > **Editor**, com um processo aberto, botão **Assistência** na barra do editor.

**O que fazer.**

1. Em **O que mudar no processo**, escreva a mudança: incluir, tirar, trocar o nome ou religar etapas, pedir uma informação a mais, dizer como o processo termina ou o que o sistema faz sozinho.
2. Clique em **Gerar proposta** e responda às perguntas, se houver.
3. Revise a lista: cada mudança mostra o **Antes** e o **Depois**, e o bloco que sai traz a marca **Removido**.
4. Clique em **Aplicar ao rascunho**, ou em **Descartar**. O painel continua aberto para outra instrução.

**O que esperar.** **Desfazer** volta a mudança inteira de uma vez. O que a assistência não conseguiu fazer aparece em **Ficou de fora**, antes de aplicar.

**O que não faz.** Não escolhe a conexão de uma tarefa automatizada: você a escolhe nas propriedades do bloco, e sem ela o processo não publica.

### Ajustar uma regra com linguagem comum

**Onde.** No **Editor**, nas propriedades de um ramo de decisão, na regra de um campo do formulário (**Descrever a regra**) ou no prazo de um bloco (**Descrever o prazo**).

**O que fazer.** Escreva a regra, por exemplo "a partir de 1.000 reais vai para a diretoria", e clique em **Pedir**.

**O que esperar.** Aparece o que foi entendido, o valor interpretado e os avisos. Em **Ver expressão** há o **Antes** e o **Depois**. O prazo mostra os dois direto. Depois escolha **Aplicar** ou **Descartar**.

Se a decisão é de uma pessoa, a condição só vale com **Decidir sozinho**. O painel avisa.

**O que não faz.**

- Não altera regra escrita à mão: **Esta regra foi escrita à mão e a assistência não a altera.**
- Não usa dado que o processo não tem. O painel diz quais dados existem.
- Não muda o caminho padrão.

### Testar e comparar antes de aplicar

**Onde.** Na proposta de regra de um ramo de decisão, botão **Testar antes de aplicar**. Regra de campo e prazo não têm esse botão.

**O que fazer.**

1. Na janela **Simular o processo**, vá até **Expectativas**.
2. Em cada caso, escolha o resultado na coluna **Esperado**. Use valores de fronteira. Para "a partir de 1.000,00": 999,99, 1.000,00 e 1.000,01.
3. Clique em **Rodar expectativas**. Se o desenho mudar, o botão passa a ser **Simular de novo**.
4. Compare as colunas **Esperado**, **Obtido** e **Situação**.
5. Feche a janela e escolha **Aplicar** ou **Descartar**.

**O que esperar.** **Isto é uma simulação. Nada foi gravado nem publicado.** Uma decisão sem condição sobre um dado de formulário não tem casos propostos.

**O que não faz.** Não grava nem publica. Não garante o resultado dos casos que você não testou.

### Explicar o caminho de um cartão

**Onde.** Menu **Quadro** > **Quadro**. Abra o cartão e, na seção **Processo**, clique em **Explicar caminho**.

**O que esperar.** Aparecem dois blocos principais: **Caminho registrado** e **O que os registros não dizem**. O que não pôde ser lido vem à parte, com a permissão que faltou. Conforme o caso, há os botões **Abrir a tarefa**, **Explicar a execução filha** e **Propor ajuste no processo**.

**O que não faz.** Não muda o cartão nem o processo. Não inventa motivo que não está registrado. Só lê o que você pode ler.

### Ajudar a preencher um campo da tarefa

**Onde.** Menu **Processos** > **Minhas tarefas**. Abra a tarefa para resolver. Sob um campo de texto, clique em **Ajudar a preencher:** seguido do nome do campo.

**O que fazer.**

1. Se quiser, escreva em **Instrução (opcional)**.
2. Clique em **Gerar sugestão**.
3. Leia o **Trecho usado** e de onde ele veio.
4. Clique em **Inserir no formulário**, ou em **Descartar sugestão**. Se o campo já tem texto, escolha **Substituir o texto** ou **Manter o atual**.
5. Revise o texto e conclua a tarefa você mesmo.

**O que esperar.** Quando não há base, não vem valor: vem a explicação do limite.

**O que não faz.** Não envia nem conclui a tarefa. Só vale para campo de texto. Não lê arquivos, comentários nem o que você já digitou no formulário.

### Quando algo der errado

Informe:

- o dia e a hora;
- o nome do espaço;
- a tela e o botão;
- a mensagem exata que apareceu, com o código de suporte, se houver;
- o que você esperava e o que veio;
- se aparecia **Resposta de teste**.

Não envie senha, chave, token, nem o texto ou os dados de pessoas reais. Recorte a imagem da tela para não mostrar esses dados.

Pare e avise na hora se algo for publicado sem você pedir, se aparecer texto de outra pessoa que você não deveria ver, ou se um dado que não devia ser enviado foi enviado.

### O que observar para avaliar

- Quanto tempo levou até a primeira simulação correta?
- Os valores de fronteira deram o resultado certo?
- O que você aceitou representava o que você queria? Se não, por quê?
- Quanto você corrigiu depois de aplicar, ou depois de inserir no campo?
- A explicação do caminho foi entendida? Faltou algo?
- Quantas vezes precisou de ajuda, e em quê?
- Alguma tela ou mensagem confundiu?
- Faria a mesma tarefa mais rápido sem a assistência?

Quem prepara anota também o gasto do mês no cartão **Operação assistida**.
