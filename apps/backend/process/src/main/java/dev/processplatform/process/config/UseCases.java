package dev.processplatform.process.config;

import java.util.Map;
import java.time.Clock;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.adapters.out.persistence.ConnectionSecretPrefix;
import dev.processplatform.process.adapters.out.persistence.DraftsBucket;
import dev.processplatform.process.adapters.out.persistence.TableName;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.application.service.ArchiveProcess;
import dev.processplatform.process.core.application.service.CreateSampleSet;
import dev.processplatform.process.core.application.service.ListSampleSets;
import dev.processplatform.process.core.application.service.PageRevisions;
import dev.processplatform.process.core.application.service.ReadRevision;
import dev.processplatform.process.core.application.service.ReadSampleSet;
import dev.processplatform.process.core.application.service.RemoveSampleSet;
import dev.processplatform.process.core.application.service.ReplaceSampleSet;
import dev.processplatform.process.core.application.service.RestoreRevision;
import dev.processplatform.process.core.application.service.ChangeConnection;
import dev.processplatform.process.core.application.service.ChangePartner;
import dev.processplatform.process.core.application.service.CompareRevisions;
import dev.processplatform.process.core.application.service.ConvertSchema;
import dev.processplatform.process.core.application.service.CreateConnection;
import dev.processplatform.process.core.application.service.CreatePartner;
import dev.processplatform.process.core.application.service.CreateProcess;
import dev.processplatform.process.core.application.service.DeactivateVersion;
import dev.processplatform.process.core.application.service.DuplicateProcess;
import dev.processplatform.process.core.application.service.EditProcess;
import dev.processplatform.process.core.application.service.GraphCheck;
import dev.processplatform.process.core.application.service.ListActivityTypes;
import dev.processplatform.process.core.application.service.ListConnections;
import dev.processplatform.process.core.application.service.ListNodeTypes;
import dev.processplatform.process.core.application.service.ListPartners;
import dev.processplatform.process.core.application.service.ListProcesses;
import dev.processplatform.process.core.application.service.ProcessQueries;
import dev.processplatform.process.core.application.service.ProcessWriteCases;
import dev.processplatform.process.core.application.service.ListRevisions;
import dev.processplatform.process.core.application.service.ListVersions;
import dev.processplatform.process.core.application.service.PublishVersion;
import dev.processplatform.process.core.application.service.ReadContract;
import dev.processplatform.process.core.application.service.ReadDraft;
import dev.processplatform.process.core.application.service.ReadVersion;
import dev.processplatform.process.core.application.service.RemoveConnection;
import dev.processplatform.process.core.application.service.RemovePartner;
import dev.processplatform.process.core.application.service.RestoreProcess;
import dev.processplatform.process.core.application.service.SaveDraft;
import dev.processplatform.process.core.application.service.SimulateProcess;
import dev.processplatform.process.core.application.service.ValidateProcess;
import dev.processplatform.process.core.application.service.ViewConnection;
import dev.processplatform.process.core.application.service.ViewPartner;
import dev.processplatform.process.core.application.service.ViewProcess;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DestinationPolicy;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.Simulation;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.ActivityCatalog;
import dev.processplatform.process.core.domain.port.out.ConnectionSecrets;
import dev.processplatform.process.core.domain.port.out.Connections;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import dev.processplatform.process.core.domain.port.out.SchemaConverter;
import dev.processplatform.process.core.domain.port.out.ServiceContracts;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão e entregues ao container. {@code Grants} chega como proxy do bean de
 * cada requisição, e por isso os casos de uso podem viver a aplicação
 * inteira.
 */
@ApplicationScoped
public class UseCases {

  /** A medida dos pedidos parados porque o access não respondeu. */
  @Produces
  @ApplicationScoped
  AccessFailureCounter accessFailures() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return reason -> metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1,
        Map.of("reason", reason));
  }

  /** A medida dos pedidos que a API responde com erro, por código. */
  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ProcessConfig config) {
    return new TableName(config.tableName());
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  DraftsBucket draftsBucket(ProcessConfig config) {
    return new DraftsBucket(config.draftsBucket());
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  ConnectionSecretPrefix connectionSecretPrefix(ProcessConfig config) {
    return new ConnectionSecretPrefix(config.connections().secretPrefix());
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  DestinationPolicy destinationPolicy(ProcessConfig config) {
    return new DestinationPolicy(config.connections().localDestinations());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  @ApplicationScoped
  GraphValidator graphValidator(ExpressionEngine expressions,
      ActivityTypes activities) {
    return new GraphValidator(expressions, activities);
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  GraphCheck graphCheck(GraphValidator validator, Connections connections,
      ActivityTypes activities, Partners partners) {
    return new GraphCheck(validator, connections,
        graph -> VersionConnections.of(graph, activities), partners);
  }

  @Produces
  @ApplicationScoped
  ListProcesses listProcesses(Grants grants, Definitions definitions) {
    return new ListProcesses(grants, definitions);
  }

  @Produces
  @ApplicationScoped
  ViewProcess viewProcess(Grants grants, Definitions definitions) {
    return new ViewProcess(grants, definitions);
  }

  @Produces
  @ApplicationScoped
  CreateProcess createProcess(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock, CommandReceipts receipts) {
    return new CreateProcess(grants, definitions, drafts, clock,
        () -> new ProcessId(Ids.newId()),
        () -> new DraftRevisionId(Ids.newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  EditProcess editProcess(Grants grants, Definitions definitions,
      Clock clock, CommandReceipts receipts) {
    return new EditProcess(grants, definitions, clock, receipts);
  }

  @Produces
  @ApplicationScoped
  ArchiveProcess archiveProcess(Grants grants, Definitions definitions,
      Clock clock, CommandReceipts receipts) {
    return new ArchiveProcess(grants, definitions, clock, receipts);
  }

  @Produces
  @ApplicationScoped
  RestoreProcess restoreProcess(Grants grants, Definitions definitions,
      Clock clock, CommandReceipts receipts) {
    return new RestoreProcess(grants, definitions, clock, receipts);
  }

  @Produces
  @ApplicationScoped
  DuplicateProcess duplicateProcess(Grants grants, Definitions definitions,
      DraftDocuments drafts, CommandReceipts receipts, Clock clock) {
    return new DuplicateProcess(grants, definitions, drafts, receipts, clock,
        () -> new ProcessId(Ids.newId()),
        () -> new DraftRevisionId(Ids.newId()));
  }

  @Produces
  ProcessQueries processQueries(ListProcesses listProcesses,
      ViewProcess viewProcess) {
    return new ProcessQueries(listProcesses, viewProcess);
  }

  @Produces
  ProcessWriteCases processWriteCases(CreateProcess createProcess,
      EditProcess editProcess, ArchiveProcess archiveProcess,
      RestoreProcess restoreProcess, DuplicateProcess duplicateProcess) {
    return new ProcessWriteCases(createProcess, editProcess, archiveProcess,
        restoreProcess, duplicateProcess);
  }

  @Produces
  @ApplicationScoped
  ReadDraft readDraft(Grants grants, Definitions definitions,
      DraftDocuments drafts) {
    return new ReadDraft(grants, definitions, drafts);
  }

  @Produces
  @ApplicationScoped
  SaveDraft saveDraft(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock, CommandReceipts receipts) {
    return new SaveDraft(grants, definitions, drafts, clock,
        () -> new DraftRevisionId(Ids.newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  ListRevisions listRevisions(Grants grants, Definitions definitions) {
    return new ListRevisions(grants, definitions);
  }

  @Produces
  @ApplicationScoped
  PageRevisions pageRevisions(Grants grants, Definitions definitions) {
    return new PageRevisions(grants, definitions);
  }

  @Produces
  @ApplicationScoped
  ReadRevision readRevision(Grants grants, Definitions definitions,
      DraftDocuments drafts) {
    return new ReadRevision(grants, definitions, drafts);
  }

  @Produces
  @ApplicationScoped
  RestoreRevision restoreRevision(Grants grants, Definitions definitions,
      DraftDocuments drafts, Clock clock, CommandReceipts receipts) {
    return new RestoreRevision(grants, definitions, drafts, clock,
        () -> new DraftRevisionId(Ids.newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  ListSampleSets listSampleSets(Grants grants, Definitions definitions,
      SampleSets sets) {
    return new ListSampleSets(grants, definitions, sets);
  }

  @Produces
  @ApplicationScoped
  ReadSampleSet readSampleSet(Grants grants, Definitions definitions,
      SampleSets sets) {
    return new ReadSampleSet(grants, definitions, sets);
  }

  @Produces
  @ApplicationScoped
  CreateSampleSet createSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, Clock clock, CommandReceipts receipts) {
    return new CreateSampleSet(grants, definitions, sets, clock,
        () -> new SampleSetId(Ids.newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  ReplaceSampleSet replaceSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, Clock clock, CommandReceipts receipts) {
    return new ReplaceSampleSet(grants, definitions, sets, clock, receipts);
  }

  @Produces
  @ApplicationScoped
  RemoveSampleSet removeSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, CommandReceipts receipts) {
    return new RemoveSampleSet(grants, definitions, sets, receipts);
  }

  @Produces
  @ApplicationScoped
  ListNodeTypes listNodeTypes(Grants grants) {
    return new ListNodeTypes(grants);
  }

  @Produces
  @ApplicationScoped
  ValidateProcess validateProcess(Grants grants, Definitions definitions,
      Versions versions, GraphCheck check) {
    return new ValidateProcess(grants, definitions, versions, check);
  }

  @Produces
  @ApplicationScoped
  SimulateProcess simulateProcess(Grants grants, Definitions definitions,
      Versions versions, ExpressionEngine expressions,
      ActivityTypes activities) {
    return new SimulateProcess(grants, definitions, versions,
        new Simulation(expressions, activities));
  }

  @Produces
  @ApplicationScoped
  CompareRevisions compareRevisions(Grants grants, Definitions definitions,
      DraftDocuments drafts, Versions versions) {
    return new CompareRevisions(grants, definitions, drafts, versions);
  }

  @Produces
  @ApplicationScoped
  PublishVersion publishVersion(Grants grants, Definitions definitions,
      DraftDocuments drafts, Versions versions, CommandReceipts receipts,
      GraphCheck check, Clock clock) {
    return new PublishVersion(grants, definitions, drafts, versions, receipts,
        check, clock);
  }

  @Produces
  @ApplicationScoped
  ListVersions listVersions(Grants grants, Definitions definitions,
      Versions versions) {
    return new ListVersions(grants, definitions, versions);
  }

  @Produces
  @ApplicationScoped
  ReadVersion readVersion(Grants grants, Definitions definitions,
      Versions versions) {
    return new ReadVersion(grants, definitions, versions);
  }

  @Produces
  @ApplicationScoped
  DeactivateVersion deactivateVersion(Grants grants, Definitions definitions,
      Versions versions, CommandReceipts receipts) {
    return new DeactivateVersion(grants, definitions, versions, receipts);
  }

  @Produces
  @ApplicationScoped
  ListActivityTypes listActivityTypes(Grants grants, ActivityCatalog catalog) {
    return new ListActivityTypes(grants, catalog);
  }

  @Produces
  @ApplicationScoped
  ConvertSchema convertSchema(Grants grants, SchemaConverter converter) {
    return new ConvertSchema(grants, converter);
  }

  @Produces
  @ApplicationScoped
  ReadContract readContract(Grants grants, Definitions definitions,
      ServiceContracts contracts) {
    return new ReadContract(grants, definitions, contracts);
  }

  @Produces
  @ApplicationScoped
  ListConnections listConnections(Grants grants, Connections connections) {
    return new ListConnections(grants, connections);
  }

  @Produces
  @ApplicationScoped
  ViewConnection viewConnection(Grants grants, Connections connections) {
    return new ViewConnection(grants, connections);
  }

  @Produces
  @ApplicationScoped
  CreateConnection createConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, Clock clock, DestinationPolicy destinations,
      CommandReceipts receipts) {
    return new CreateConnection(grants, connections, secrets, clock,
        () -> new ConnectionId(Ids.newId()), destinations, receipts);
  }

  @Produces
  @ApplicationScoped
  ChangeConnection changeConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, Clock clock, DestinationPolicy destinations,
      CommandReceipts receipts) {
    return new ChangeConnection(grants, connections, secrets, clock,
        destinations, receipts);
  }

  @Produces
  @ApplicationScoped
  RemoveConnection removeConnection(Grants grants, Connections connections,
      ConnectionSecrets secrets, CommandReceipts receipts) {
    return new RemoveConnection(grants, connections, secrets, receipts);
  }

  @Produces
  @ApplicationScoped
  ListPartners listPartners(Grants grants, Partners partners) {
    return new ListPartners(grants, partners);
  }

  @Produces
  @ApplicationScoped
  ViewPartner viewPartner(Grants grants, Partners partners,
      Definitions definitions) {
    return new ViewPartner(grants, partners, definitions);
  }

  @Produces
  @ApplicationScoped
  CreatePartner createPartner(Grants grants, Partners partners, Clock clock,
      CommandReceipts receipts) {
    return new CreatePartner(grants, partners, clock,
        () -> new PartnerId(Ids.newId()), receipts);
  }

  @Produces
  @ApplicationScoped
  ChangePartner changePartner(Grants grants, Partners partners, Clock clock,
      CommandReceipts receipts) {
    return new ChangePartner(grants, partners, clock, receipts);
  }

  @Produces
  @ApplicationScoped
  RemovePartner removePartner(Grants grants, Partners partners,
      Definitions definitions, CommandReceipts receipts) {
    return new RemovePartner(grants, partners, definitions, receipts);
  }
}
