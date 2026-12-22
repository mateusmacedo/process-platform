---
name: skill-ddd
description: >-
  Modelagem de domínio no núcleo puro dos serviços de `apps/backend` (projeto `core/` em Java, `internal/core` em Go): agregados, value objects, eventos de domínio, repositórios como portas, casos de uso e fronteiras de contexto. Use ao modelar regra de negócio, criar entidade, agregado ou value object, publicar evento de domínio ou separar contextos. NÃO usar para estrutura de pastas e camadas (use skill-architecture-patterns) nem para traduzir erro em HTTP, Lambda ou fila (use skill-error-handling).
---

# DDD no núcleo puro

> **O domínio de negócio mora nos serviços Java, no `core/` de cada um** (`access`, `board`, `integration`, `process`, `run` e `task`); o `backoffice-bff` (sessão, tradução e mudanças) e o `activity-worker` (execução das atividades) são núcleos Go sem contextos de domínio. Os exemplos abaixo usam um `Order` **fictício**, num serviço fictício `sales`, para mostrar o padrão com evento de domínio e relógio sem copiar um serviço real; o estilo é o do `access`: `record` imutável, validação no construtor compacto, erro de domínio com `code` e `Uni` nas portas. Não o trate como modelo do produto nem o crie em código real sem um pedido. DDD só compensa onde as regras são complexas: um caso de uso que só lê e devolve dispensa agregado.

## Quando usar

- Modelar regras de negócio com invariantes que mudam ao longo do tempo.
- Criar agregado, value object ou evento de domínio no núcleo de um serviço.
- Decidir se duas ideias são o mesmo contexto ou dois.

## Onde o domínio mora

Tudo isto fica no núcleo, **sem import de runtime** (Quarkus, Lambda, HTTP, SDK da AWS), como pede `docs/adr/0008-adapters-de-runtime.md`. Em Java o compilador garante: o Quarkus não está no classpath do `<serviço>-core`, cuja única dependência é o Mutiny (`docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md`).

| Conceito | Java (`core/`, pacote `dev.processplatform.<serviço>.core`) | Go |
| -------- | ----------------------------------------------------------- | -- |
| Agregado, entidade, value object | `domain/model/` | `internal/core/<contexto>/` |
| Evento de domínio | junto do agregado, em `domain/model/` | junto do agregado |
| Erro de domínio | `<Serviço>Error` na raiz do núcleo (`AccessError`) | `internal/core/errors.go` |
| Porta de repositório e de publicação | `interface` em `domain/port/out/`, no vocabulário do domínio | `interface` no pacote que a consome |
| Caso de uso | uma classe por ação, em `application/service/` | `internal/core/<contexto>/` |
| Implementação das portas (DynamoDB, SQS) | aplicação Quarkus, `adapters/out/persistence/` | fora do núcleo (adapter) |
| Montagem dos casos de uso | aplicação Quarkus, `config/UseCases` | `cmd/<svc>/` |

A lista completa de pacotes Java está na rule `services-java`; o formato dos erros e a regra de import, em `skill-error-handling` e `skill-architecture-patterns`. Exemplos em Go em `references/go.md`.

## Linguagem ubíqua e contexto

- Identificadores em inglês (`AGENTS.md`), com os termos do negócio. Texto de mensagem ao usuário em PT-BR.
- **Contexto delimitado**: um modelo, uma linguagem. Se a mesma palavra significa coisas diferentes em duas áreas, são dois contextos.
- Contexto vira **pasta** enquanto compartilha deploy, escala e dados; vira **serviço próprio** quando precisa dos seus. Em Go, `internal/core/<contexto>/`. Em Java, cada serviço é um contexto, com as camadas direto no pacote do núcleo (rule `services-java`).
- Contextos não importam o interior um do outro. Cruzam fronteira por **evento** ou contrato explícito, e quem traduz o modelo alheio para o seu é um adapter (camada anticorrupção).
- **Consulta sim, operação só por mensagem** (ADR 0024): um contexto pode ler outro serviço por consulta síncrona, atrás de uma porta na língua do domínio; o que muda estado em outro contexto de outro serviço passa por recurso compartilhado de L2 (fila, tópico, barramento), cujo dono é o Terraform (regra 2 do ADR 0004), e nunca por chamada direta.

## Value object

Imutável, sem identidade, igual por valor, válido desde a construção. Em Java é um `record`: `equals` e `hashCode` vêm prontos, e a validação fica no construtor compacto, como no `WorkspaceId` e no `Role` do `access`. Operações devolvem um valor novo. Dinheiro em inteiro (centavos, `long`), nunca em `double`.

```java
package dev.processplatform.sales.core.orders.domain.model;

import dev.processplatform.sales.core.SalesError;
import java.util.Objects;

public record Money(long cents, String currency) {

  public Money {
    Objects.requireNonNull(currency, "currency");
    if (cents < 0) {
      throw SalesError.invalidInput("O valor não pode ser negativo");
    }
  }

  public static Money zero(String currency) {
    return new Money(0, currency);
  }

  public Money plus(Money other) {
    if (!currency.equals(other.currency())) {
      throw SalesError.invalidInput("Moedas diferentes não se somam");
    }
    return new Money(Math.addExact(cents, other.cents()), currency);
  }

  public Money times(int factor) {
    return new Money(Math.multiplyExact(cents, factor), currency);
  }
}
```

O `SalesError` é o erro de domínio do serviço fictício, no molde do `AccessError` (enum `Code` e fábricas estáticas; veja `skill-error-handling`). `Math.addExact` faz o estouro falhar, em vez de virar um valor negativo.

## Agregado e eventos de domínio

Fronteira de consistência: **uma transação altera um agregado**. A exceção existe só quando a invariante cruza agregados e o banco grava tudo numa transação: no `board`, a lista fechada do ADR 0037 (criar e mover cartão, entre outros). Regras:

- Só a raiz é acessível de fora. O agregado é um `record` imutável, como o `Role` e o `Membership` do `access`: a mudança é um método que valida a invariante e devolve uma instância nova (`changedTo`, `withRoles`), e as coleções são copiadas no construtor (`List.copyOf`, `Set.copyOf`).
- Outro agregado é referenciado por **id** (`WorkspaceId`, `PersonId`), não por objeto.
- Agregado pequeno: se duas partes não precisam mudar juntas, são agregados separados.
- Escrita concorrente: o agregado carrega a `version` lida, e o adapter grava só se ela ainda for a gravada; senão, falha com `conflict` (o `Role` e o `Membership` do `access` fazem assim).
- Tempo e aleatoriedade entram por parâmetro: o relógio como `java.time.Clock` e o gerador de id como `Supplier`, como no `CreateWorkspace`. O núcleo fica determinístico e o teste usa `Clock.fixed`.
- O agregado **devolve** o evento junto do estado novo; o caso de uso grava e publica depois de persistir.

```java
package dev.processplatform.sales.core.orders.domain.model;

public record OrderPlaced(String orderId, long totalCents,
    String occurredAt) {
}
```

```java
package dev.processplatform.sales.core.orders.domain.model;

import dev.processplatform.sales.core.SalesError;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um pedido
 * que ainda não foi gravado; a gravação é recusada se outra chegou antes.
 */
public record Order(OrderId id, List<Line> lines, Status status,
    long version) {

  public enum Status {
    DRAFT, PLACED
  }

  public record Line(String sku, int quantity, Money unitPrice) {

    public Line {
      Objects.requireNonNull(sku, "sku");
      Objects.requireNonNull(unitPrice, "unitPrice");
      if (quantity <= 0) {
        throw SalesError.invalidInput("A quantidade deve ser positiva");
      }
    }
  }

  public record Placed(Order order, OrderPlaced event) {
  }

  private static final long UNSAVED = 0;
  private static final String CURRENCY = "BRL";

  public Order {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(status, "status");
    lines = List.copyOf(lines);
  }

  public static Order draft(OrderId id) {
    return new Order(id, List.of(), Status.DRAFT, UNSAVED);
  }

  public Order withLine(Line line) {
    if (status != Status.DRAFT) {
      throw SalesError.conflict("Pedido confirmado não aceita itens");
    }
    List<Line> changed = new ArrayList<>(lines);
    changed.add(line);
    return new Order(id, changed, status, version);
  }

  public Money total() {
    Money total = Money.zero(CURRENCY);
    for (Line line : lines) {
      total = total.plus(line.unitPrice().times(line.quantity()));
    }
    return total;
  }

  public Placed place(Instant now) {
    if (lines.isEmpty()) {
      throw SalesError.conflict("Pedido sem itens não pode ser confirmado");
    }
    Order placed = new Order(id, lines, Status.PLACED, version);
    OrderPlaced event = new OrderPlaced(id.value(), total().cents(),
        now.toString());
    return new Placed(placed, event);
  }
}
```

### Regras para eventos

- **Fato no passado** (`OrderPlaced`), com dados simples e serializáveis (`String`, número). Sem record de domínio dentro; o instante vai como texto ISO-8601.
- **Evento interno** (dentro do contexto) e **evento de integração** (cruza contexto ou serviço) são coisas diferentes. O de integração é contrato: versione-o e inclua um `eventId` para dedupe, gerado por uma porta de ids.
- A entrega na fila é **ao menos uma vez** (SQS padrão), então todo consumidor é idempotente.
- Salvar e publicar não é atômico. Se perder um evento é inaceitável, grave-o junto do agregado (outbox) e publique em um passo separado; do contrário, documente que a publicação é *best effort*. Operação para outro serviço sempre sai pela outbox (ADR 0024).

## Porta e caso de uso

O caso de uso carrega, chama o domínio, persiste e publica. **Não contém regra de negócio**: ela mora no agregado. Uma classe por ação, com um único método público `execute` (rule `services-java`). As portas são `interface`s no vocabulário do domínio, sem vazar tabela, item do SDK nem `CompletionStage`: o que faz I/O devolve `Uni` (ADR 0022), e o contrato que a assinatura não diz vai num `NOTE` acima da declaração, como no `Roles` e no `Workspaces` do `access`.

```java
package dev.processplatform.sales.core.orders.domain.port.out;

import dev.processplatform.sales.core.orders.domain.model.Order;
import dev.processplatform.sales.core.orders.domain.model.OrderId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: {@code find} emite {@code null} quando o pedido não existe;
 * {@code save} emite o pedido com a versão nova e falha com o erro de domínio
 * {@code conflict} quando a versão lida já não é a gravada.
 */
public interface Orders {

  Uni<Order> find(OrderId id);

  Uni<Order> save(Order order);
}
```

```java
package dev.processplatform.sales.core.orders.application.service;

import dev.processplatform.sales.core.SalesError;
import dev.processplatform.sales.core.orders.domain.model.Order;
import dev.processplatform.sales.core.orders.domain.model.OrderId;
import dev.processplatform.sales.core.orders.domain.port.out.OrderEvents;
import dev.processplatform.sales.core.orders.domain.port.out.Orders;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;

public final class PlaceOrder {

  private final Orders orders;
  private final OrderEvents events;
  private final Clock clock;

  public PlaceOrder(Orders orders, OrderEvents events, Clock clock) {
    this.orders = Objects.requireNonNull(orders, "orders");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Order> execute(OrderId id) {
    Objects.requireNonNull(id, "id");
    return orders.find(id).onItem().ifNull()
        .failWith(() -> SalesError.notFound("Pedido não encontrado"))
        .map(order -> order.place(clock.instant()))
        .flatMap(placed -> orders.save(placed.order())
            .call(saved -> events.publish(placed.event())));
  }
}
```

A porta `OrderEvents` tem um método só, `Uni<Void> publish(OrderPlaced event)`. A exceção lançada dentro do `map` (o `conflict` do `place`) vira falha do `Uni`, e o entrypoint a traduz. A aplicação Quarkus monta o caso de uso com os adapters reais em `config/UseCases`, com produtores CDI, porque o núcleo não conhece CDI.

O teste usa fakes em memória (como os `InMemory*` do `access-core`), `Clock.fixed` e `await().atMost(...)`: sem Quarkus nem mock. A regra "pedido sem itens não confirma" é testada no agregado; o teste do caso de uso confere a orquestração (salvou, publicou). Quando a regra envolve **dois agregados** e não cabe em nenhum, ela vira um objeto de domínio sem I/O em `domain/model`, como o `Grants` do `access`, que decide as permissões a partir do workspace, dos papéis e do vínculo.

## Anti-padrões

| Anti-padrão | Correção |
| ----------- | -------- |
| Regra de negócio no recurso JAX-RS ou no handler | Mova para o agregado ou caso de uso; o entrypoint só traduz |
| Modelo anêmico: classe com setters e regra espalhada pelos casos de uso | `record` imutável com o comportamento no agregado |
| Agregado grande que carrega tudo | Divida por fronteira de consistência; referencie por id |
| Entidade com anotação do SDK ou do ORM (`@DynamoDbBean`) | O item da tabela é outra classe no adapter (`RoleItem`), que mapeia domínio e persistência |
| Status HTTP dentro do erro de domínio | Erro com `code`; o `ErrorMapper` traduz |
| `CompletionStage` ou `CompletableFuture` na porta | `Uni`; o adapter converte o que o SDK devolve |
| `Uni` em value object ou regra sem I/O | Código síncrono; o reativo só onde há I/O |
| Evento mutável ou com objeto de domínio dentro | Evento é `record` com dados simples |
| Compartilhar tipos de domínio entre contextos ou serviços | Contrato de integração próprio e camada anticorrupção |

Em núcleo pequeno, `record`s imutáveis e métodos que devolvem um valor novo já são DDD suficiente. Use mais estrutura quando há estado com invariantes que evoluem.

## Checklist

- [ ] Linguagem do código alinhada ao negócio; contextos identificados.
- [ ] Value objects imutáveis, válidos no construtor, iguais por valor.
- [ ] Agregado pequeno, imutável, com `version` para escrita concorrente; outros agregados por id.
- [ ] Núcleo sem `Instant.now()`, `UUID.randomUUID()` nem import de runtime: relógio e ids entram por parâmetro.
- [ ] Eventos serializáveis, publicados depois de persistir, consumidores idempotentes.
- [ ] Portas no vocabulário do domínio, com `Uni` onde há I/O; implementação fora do núcleo.
- [ ] Erros de domínio sem status HTTP.

## Veja também

- `references/go.md` (agregado, value object e portas em Go).
- Rule `services-java` (pacotes e casos de uso em Java) e o código do `access-core`.
- `docs/adr/0008-adapters-de-runtime.md`, `docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md`, `docs/adr/0004-serverless-e-terraform.md` e `docs/adr/0009-camadas-e-ordem-de-implantacao.md`.
- Skills `skill-architecture-patterns` e `skill-error-handling`.
