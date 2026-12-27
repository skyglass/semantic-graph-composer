# The Aggregate Repository

How a client application saves, finds, and deletes its aggregates through SQL Gateway Composer with the library's own
repository, writes asynchronously with idempotency keys, reads what became of a save, records domain events, and asks
its own SQL questions. The examples are Money Trail's, the bank of the demo (`semantic-graph-demo`): customers, their
accounts, and transfers between them.

Every Java snippet on this page compiles: `UserGuideSnippetsTest` of `semantic-graph-demo` compiles the snippets of
the page, in order, against the library and Money Trail's classes, so the page cannot drift from the API.

## 1. Set up the repositories

Give the repositories the gateway's data source, the compiled semantic model, the SQL module of the database, the
schema, and the concrete classes of the aggregates. Use the same data source for your Spring transactions, so the
saves of one transaction share its connection:

```java
SemanticModel model = SemanticModels.load(Account.class.getClassLoader());
SemanticGraphRepositories repositories = new SemanticGraphRepositories(dataSource, model, new PostgresqlDatabase(),
        Optional.of("money_trail"), Account.class, Customer.class, Transfer.class);
// Once the migrations ran and before the first transaction: checks that the migrations gave every table of an aggregate
// with asynchronous writes its version guard, so a stale asynchronous save is refused (ADR-36); it sends no DDL.
repositories.guardVersions();
TransactionTemplate transaction = new TransactionTemplate(new SemanticGraphTransactionManager(dataSource));
```

The version guards are part of the generated migration, as the append-only triggers are: a reviewer sees them in
`V<n>__semantic_graph_<major>_<minor>.sql`, Flyway records them, and the application's login needs no right to create
functions or triggers, also with a separate migration login (`spring.flyway.user`). A library upgrade that changes a
guard writes it into the client's next migration, also when the semantic model did not change; until that migration
ran, the repositories refuse to start (`E-SGR-SPR-24`). A client of a release whose migrations were written before
(schema generation 3 and earlier) still creates its guards when it starts, and leaves a guard the migration created as it
is.

`SemanticGraphTransactionManager` is Spring's JDBC transaction manager that also answers a commit the gateway refuses
with the library's error (section 4); Spring Boot's auto-configuration provides it when the application defines no
transaction manager of its own.

The data source reaches the gateway's PostgreSQL port, the one on which the gateway reads its write markers (RI-10).

### The database's plugin

The SQL module of the database (`new PostgresqlDatabase()` above) is a plugin of the library, found on the class
path. With Spring Boot, inject the `SqlDatabase` bean: the auto-configuration chooses the plugin of
`semantic-graph.database`, else the only plugin on the class path, else the plugin of the database the connection
reports. The build chooses the same way, by the `database` parameter of `semantic-graph-maven-plugin`'s goals
(`-DsemanticGraph.database=PostgreSQL`) or its only plugin, and records the database in
`META-INF/semantic-graph/releases/database` with the migrations; commit that file with them. An application that
starts on another database is refused (`E-SGR-SPR-31`), as are a database without a plugin (`E-SGR-SQL-11`), two
plugins for one database (`E-SGR-SQL-12`), and a plugin built against another version of `semantic-graph-sql-spi`
(`E-SGR-SQL-10`).

### The database's own driver instead of the gateway

The same application also runs on PostgreSQL's own JDBC driver straight to the database, for a local run or a test
without a gateway: change only the JDBC URL, and let the repositories tell the connection once at start (ADR-53):

```java
// The value of semantic-graph.connection (SemanticGraphProperties.connection()): gateway, database, or empty.
SemanticGraphRepositories onItsConnection = repositories.connection("");
```

* **How it tells:** a `jdbc:sgc:` URL is the gateway. On a `jdbc:postgresql:` URL the repositories send the gateway's
  own command `SHOW GATEWAY SCHEMAS` once; the database refuses it as a syntax error (SQLSTATE `42601`), and the
  gateway answers it.
* **The setting is a check:** with `semantic-graph.connection` set, a data source that reaches the other connection
  refuses the start with `E-SGR-SPR-28`; leave it out to take what the probe tells.
* **One difference, asynchronous writes:** they exist only through the gateway. On the database an aggregate with
  `@AsynchronousWrites` is saved synchronously, without an idempotency key, its version checked at the save
  (`E-SGR-SPR-2` for a stale copy), and one warning at start names these aggregates (`W-SGR-SPR-1`). Outcomes
  (section 4) and the version guards are the gateway's and are not read there.
* **What the gateway adds:** only through the gateway is the database replicable and replayable; it is the recommended
  connection.

## 2. Save, find, and delete

```java
SemanticGraphRepository<Customer, String> customers = repositories.repository(Customer.class);
SemanticGraphRepository<Account, String> accounts = repositories.repository(Account.class);

customers.save(Customer.named("Anna Weiss"));
Customer anna = customers.findById("Anna Weiss").orElseThrow();
accounts.save(anna.holds("MT-01", "personal"));   // an account, with asynchronous writes
customers.save(anna);                             // the customer, with synchronous writes

accounts.save(Account.open("MT-02", "personal", BigDecimal.ZERO));
accounts.delete(accounts.findById("MT-02").orElseThrow());
```

`save` inserts an aggregate at version 1, or changes it from the version it was loaded at to the next; when another
instance changed it meanwhile, the save is refused with `E-SGR-SPR-2` (synchronous) or `E-SGR-SPR-7` (asynchronous).
`findById` in the session of an asynchronous save waits for the gateway to apply it.

**A deleted aggregate stays as a tombstone.** The delete of an aggregate with asynchronous writes and a version keeps
its row at the next version with `deleted_at` set; it keeps the identity, the version, and the required values, and
clears the optional ones. `findById` and the semantic queries no longer find it, but a query that follows a reference
into it still finds the rows that refer to it, so a history through a deleted aggregate stays whole. The version guard
refuses every later write of the tombstone, a stale save as well as a new aggregate with its identity
(`E-SGR-SPR-19`): give a new aggregate a new identity. An aggregate with synchronous writes, or without a version,
still loses its row.

The tombstones need a schema of the third generation (ADR-39) and a reader that leaves them out, so an instance of an
earlier release must no longer run. The repositories leave tombstones by themselves when the release before the
client's has the third generation too, or when the class path has no earlier release; otherwise the operator turns
them on once the rollout has finished, and off again to remove rows as before:

```java
SemanticGraphRepositories afterTheRollout = repositories.tombstones(true);
```

## 3. Asynchronous writes and their idempotency keys

An aggregate with `@AsynchronousWrites` (Money Trail's Account and Transfer) is written with the gateway's
`/* sgc: async */` marker: the gateway answers at once and applies the transaction later, once. The transaction takes
the idempotency key of its first save, `<Aggregate>:<identity>:<version>`, so a transaction sent again after a lost
answer takes effect once. A booking saves the transfer first, then both accounts, in one transaction:

```java
Booking booking = new Booking(UUID.randomUUID(), accounts.findById("MT-01").orElseThrow(),
        accounts.findById("MT-03").orElseThrow(), new BigDecimal("100"), Instant.now());
transaction.executeWithoutResult(status -> {
    for (Object change : booking.changes()) {
        if (change instanceof Transfer transfer) {
            repositories.repository(Transfer.class).save(transfer);
        } else {
            accounts.save((Account) change);
        }
    }
});
String key = WriteMarker.idempotencyKey("Transfer", booking.transferId(), 1);   // "Transfer:<id>:1"
```

Two rules hold for every transaction:

* **One way only.** A transaction saves only aggregates with asynchronous writes, or only aggregates without them; the
  second kind is refused with `E-SGR-SPR-3`, because the gateway writes a transaction one way only. In Money Trail,
  the customer and the account it opens are saved in separate transactions, as above.
* **A version.** An aggregate with asynchronous writes needs a version, which its idempotency key names: Money
  Trail's Account and Transfer have `version`: BIGINT, aggregate version, in `model.md`. An aggregate without one fails
  the build with `E-SGR-PROC-11` (ADR-35).

**A deletion has the application's time.** A deleted aggregate with asynchronous writes stays as a tombstone whose
`deleted_at` is the time the application chose, never the database's clock: the time of its closing event's
`@RecordedAt` field when it registered one, or the time passed to `delete(aggregate, at)`. Choose it once per business
operation, as an event's time, so that a resend after a lost answer is the same transaction and the gateway takes it
once; a deletion with neither is refused before anything is sent (`E-SGR-SPR-23`). Since the reports read
`deleted_at`, keep the clocks of the application's instances in sync (NTP), as for the events' `recorded_at`.

**An append-only aggregate is only inserted.** A record whose correction is a new record, such as a receipt, has the kind
`aggregate, append only` (or `aggregate, append only, asynchronous writes`) in `model.md`, which generates
`@Aggregate(value = "Receipt", appendOnly = true)`. It has no version, also with asynchronous writes: `save` always
inserts it, under the key `Receipt:<id>:1`, and a version fails the build with `E-SGR-PROC-14`. Saving it again,
changed or under the identity of another one, and `delete` are refused with `E-SGR-SPR-20` (with asynchronous
writes, a second one under the used key with `E-SGR-SPR-12`); record a new aggregate that names the one it corrects.
The database refuses it too, for every login and also for SQL that bypasses the library: the migration gives every table
of the aggregate a trigger that refuses each update and delete with SQLSTATE `SGR08` (`E-SGR-SQL-9`), which the
outcome of an asynchronous transaction answers as `E-SGR-SPR-20` (ADR-43). A migration never changes its stored rows:
the build refuses replacing one of its attributes with copied values (`E-SGR-MIG-8`), so deprecate the attribute
without `replacedBy` and let the new one stay empty in the rows written before it.

**A separate migration login.** When the application sets `spring.flyway.user` (and `spring.flyway.password`, and
`spring.flyway.url` when it differs) to a login other than `spring.datasource.username`, the semantic model's migrations
run as that login, as Spring Boot's Flyway does, and then the library revokes `UPDATE`, `DELETE`, and `TRUNCATE` on
every table of an append-only aggregate from the application's login and grants it `SELECT` and `INSERT`; the gateway
then refuses its changes of them by the grants as well. Running it again at the next start changes nothing; a refused
grant fails the start with `E-SGR-SPR-21`.

**An attribute with allowed values.** An attribute that takes only some values, such as a tier, lists them in
`model.md`: `` `tier`: TEXT, required, one of `basic`, `premium` ``, which generates
`@Attribute(required = true, values = { "basic", "premium" })` (ADR-44). `save` refuses another value before any
statement is sent, with `E-SGR-SPR-22`; the table checks the values too (the constraint `<table>_<column>_values`), so
SQL that bypasses the library is refused with SQLSTATE `23514`. Adding a value is a compatible change; removing one
needs it marked `` `gold` (deprecated) `` in an earlier release, and the migration fails with SQLSTATE `23514`, changing
nothing, while a stored row still holds it: change those rows first.

## 4. What became of a save

The answer of an asynchronous commit says only that the gateway took the transaction. Ask for its outcome by key,
outside the transaction that sent it and with the login that saved; the repositories ask the gateway
(`SHOW GATEWAY OUTCOME`) on a connection of their own, through its PostgreSQL protocol:

```java
SaveOutcome outcome = repositories.awaitOutcome(key, Duration.ofSeconds(30));
switch (outcome.state()) {
    case APPLIED -> System.out.println("booked");
    case PENDING -> System.out.println("not applied yet: ask again later");
    case UNCHANGED -> System.out.println("applied, but changed no row: " + outcome.refusal().orElseThrow().code());
    case REFUSED -> System.out.println("refused: " + outcome.refusal().orElseThrow().code());
    case UNKNOWN -> System.out.println("not known to the gateway");
}
```

`outcome(key)` answers at once; `awaitOutcome` waits in the gateway until it applied or refused the transaction, or the
timeout passed (pending), asking again every 5 seconds, the gateway's longest wait. Take the key from
`repository.idempotencyKey(saved)`, which knows a retry key.

**A deadline.** Every asynchronous transaction carries a deadline, 30 seconds by default: one the gateway has not
started to apply by then is never applied and is refused with `E-SGR-SPR-17`. Set it with
`repositories.deadline(properties.async().deadline())` from `semantic-graph.async.deadline`. `awaitOutcome(key)`
without a timeout waits for the deadline and 5 seconds more, so it answers pending only when the gateway's apply is
further behind. A resend that crosses a rollout which changed the deadline differs from what was sent, and is refused
with `E-SGR-SPR-12`.

**Saving again after a refusal.** A key whose transaction was refused is never applied again. Once the repositories
read a refusal of a key (`outcome` or `awaitOutcome`), the next save of that aggregate at the same version goes under a
retry key, such as `Transfer:<id>:1:2`, and is applied; a resend after a lost answer, with no refusal read, keeps its
key and is taken once. The repositories remember this only while the application runs: after a restart, read the
outcome before saving again.

**A synchronous save whose commit was cut.** When the connection is lost or the commit is cancelled before the
database answered, nobody knows whether the save took effect, and the gateway may still apply it: the repository, or
`SemanticGraphTransactionManager` inside a transaction, fails with `E-SGR-SPR-16`, naming the aggregate and its
version. Find the aggregate again before saving it. A transaction refused with
`E-SGR-SPR-7` was stale: another save changed its aggregates first. Find them again and save the change again; never
send the refused transaction again.

* **Refused, deleted:** an aggregate of the transaction was deleted meanwhile and kept as a tombstone, or the
  transaction inserts a new aggregate with a deleted aggregate's identity (`E-SGR-SPR-19`); none of it took effect.
* **Unchanged:** the gateway applied the transaction, but a statement that had to change a row changed none, because
  another instance deleted its aggregate meanwhile while deletes still removed rows; the rest of the transaction took effect (`E-SGR-SPR-13` names the
  statements). Correct it, as Money Trail's clerk books a payment back. The repositories know which statements had to
  change a row only for transactions this process sent; for others, they answer applied.
* **Unknown:** the gateway does not answer the key: it remembers the last 100,000 asynchronous transactions, and a key
  answers only the login that saved it.

**A different transaction under a used key.** Two instances that change the same version of an aggregate send the same
idempotency key. The gateway takes the first and refuses the second at its commit, applying none of it, and the commit
fails with `E-SGR-SPR-12`: from the repository when it commits on its own, from `SemanticGraphTransactionManager` inside
a transaction. So does a retry that differs from what was sent: one sent by a release that writes another column, or one
that set its event's time again. Find the aggregates again and save the change on the stored version, and set an event's
`@RecordedAt` time once per business operation, so that a true resend stays the same and is taken once.

**Bookings in a row.** A booking that reads an account another booking just changed reads the version before that
change until the gateway applied it, and is refused as stale. Wait for the first booking's outcome before the next one
that touches the same account, or book again on `E-SGR-SPR-7`, as Money Trail's clerk does:

```java
Booking next = new Booking(UUID.randomUUID(), accounts.findById("MT-01").orElseThrow(),
        accounts.findById("MT-03").orElseThrow(), new BigDecimal("50"), Instant.now());
if (repositories.awaitOutcome(key, Duration.ofSeconds(30)).state() == SaveOutcome.State.APPLIED) {
    // the accounts read for the next booking now carry the first booking's versions
    System.out.println("book " + next.transferId() + " next");
}
```

## 5. Domain events

An aggregate registers the facts its change makes true, and the repository writes them into the aggregate's event table
(`<aggregate>_event`) in the change's own transaction (ADR-38). The event is a record of the semantic model with one
`Instant` field annotated `@RecordedAt`, set once per business operation, so a resend repeats it:

```java
@DomainEvent(aggregate = TransferBase.class)
public record MoneyTransferredExample(UUID transferId, String source, String target, BigDecimal amount,
        @RecordedAt Instant bookedAt) {
}
```

In Money Trail, `Transfer.between` registers `MoneyTransferred` with `registerEvent`; the booking above records it with
the transfer. The auditor reads it with who booked it and when:

```sql
SELECT event_type, recorded_by, recorded_at FROM transfer_event WHERE transfer_id = ? ORDER BY aggregate_version, sequence
```

An event of another aggregate is refused with `E-SGR-SPR-10`, an event without a recording time with `E-SGR-SPR-11`.

## 6. A client of an earlier release

During a rollout, clients of the previous release keep writing with their released model to the schema that release
created. A schema of the first generation has no event tables, so a client of such a release records no events
(ADR-39):

```java
SemanticGraphRepositories releaseOne = repositories.schemaGeneration(1);
```

The released model file (`META-INF/semantic-graph/releases/model-<version>.json`) names its `schemaGeneration`.

## 7. Native queries: your own SQL

A report the semantic queries cannot ask is a native query of the client: one `SELECT` in
`src/main/resources/semanticgraph/queries/<name>.sql`, read through the gateway:

```java
SemanticGraphTemplate reports = new SemanticGraphTemplate(new JdbcTemplate(dataSource),
        new SemanticGraphTranslator(model, new PostgresqlDatabase(), Optional.of("money_trail"), "money_trail_graph"));
List<Map<String, Object>> cashFlow = reports.nativeQuery("monthly-cash-flow",
        Map.of("zone", "UTC", "noOwner", "no owner"));
```

The build checks every query against the semantic model (`E-SGR-SQL-1` to `-5`): it must be one `SELECT`, name only
tables and columns of the model, and hold no value written into the SQL. Every value is a named parameter, also a
constant such as the time zone: Money Trail's `monthly-cash-flow.sql` takes its month with `timezone(:zone, t.booked_at)`,
never `'UTC'`. A name the class path lacks is refused at run time with `E-SGR-SPR-1`.

A native query reads tombstones too, so it leaves them out itself: the build refuses a query that reads a table with
tombstones, as what it asks for, without naming its `deleted_at` column (`E-SGR-SQL-8`). Money Trail's reports read
`transfer t ... WHERE t.deleted_at IS NULL`. A table joined only on its identity, following another table's reference,
needs no condition, so the money a closed account sent and received stays in the history.

## 8. The gateway version

This page was checked against SQL Gateway Composer `7d816880cb068e43f4673c07b84ae87b88993221`
(`sql-gateway-composer.commit`). At that version:

* **A missing grant:** the gateway decides an asynchronous write from a snapshot of the grants and refuses one the
  application's login may not make with `E-SGC-122`; it reads the grants again at once before it refuses, so a retry
  after the DBA granted the privilege is taken, within a second. When the gateway cannot read the grants, the write is
  refused with `E-SGC-125`, which may be retried.
* **Plain writes only:** an asynchronous write that reads another relation, such as `ON CONFLICT` or a subquery, is
  refused with `E-SGC-126`; the repository never writes one. Write such a statement synchronously.

## 9. Error codes

Every error the library raises while the application runs carries its next step, so a caller can act without reading
the text: `NextStep.of(exception)` reads the library's exception and a database error inside Spring's or JDBC's
exceptions, and `SemanticGraphException.nextStep()` the library's own. `RETRY` sends the same call again, only for a
read or a write under its idempotency key; `FIND_AGAIN` finds the aggregate again and applies the change to what is
stored, also after a dropped connection or a database error the library does not know, since whether it took effect is
unknown; `FIX_INPUT` changes the call or its data; `FIX_DEPLOYMENT` is for an operator. A build error has none.

```java
class SaveWithItsNextStep {
    /** Saves once; when the error says so, finds the aggregate again and applies the change to what is stored. */
    static void save(final Runnable save, final Runnable findAgainAndSave) {
        try {
            save.run();
        } catch (final RuntimeException failure) {
            if (NextStep.of(failure).filter(step -> step == NextStep.FIND_AGAIN).isEmpty()) {
                throw failure;
            }
            findAgainAndSave.run();
        }
    }
}
```

| Code | What happened | Mitigation | Next step |
|---|---|---|---|
| `E-SGR-SPR-1` | The class path has no native query of that name. | Put the query into src/main/resources/<resource>, where the build checks it against the semantic model. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-2` | Another instance changed the aggregate since it was loaded (synchronous writes). | Find it again, apply the change to what is stored, and save it again. | `FIND_AGAIN` |
| `E-SGR-SPR-3` | One transaction saves aggregates with asynchronous and with synchronous writes. | Save aggregates with asynchronous writes and aggregates without them in separate transactions: the gateway writes a transaction one way only. | `FIX_INPUT` |
| `E-SGR-SPR-4` | The repository cannot map the class: a field is missing, it is no aggregate, or it has no constructor without parameters. | Annotate one field per attribute and relationship of the aggregate, as the generated base classes do. Ask for the repository of a class annotated with @Aggregate, or of a subclass of one. Give the class a constructor without parameters; it may be private. | `FIX_INPUT` |
| `E-SGR-SPR-5` | Finding, saving, or reading the outcome failed in the database or the connection. | Check the connection to the gateway and that the schema has the tables of the semantic model. Check the connection to the gateway; an aggregate with asynchronous writes can be saved again with the same version, and the gateway applies it once. Check the connection to the gateway; ask for the outcome outside a transaction, with the login that saved. | `RETRY` |
| `E-SGR-SPR-6` | The database is more than one release ahead of the client. | Deploy a client of release <release> or later. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-7` | The gateway refused a stale asynchronous transaction and applied none of its writes. | Find the aggregates again, apply the change to what is stored, and save them again; never send the refused transaction again. | `FIND_AGAIN` |
| `E-SGR-SPR-8` | The gateway refused an asynchronous transaction for another reason and applied none of its writes. | Correct what the database refused, then save the aggregates again with their next version. | `FIND_AGAIN` |
| `E-SGR-SPR-9` | Giving a table its version guard failed. | Call guardVersions() once the migrations ran and before the first transaction, and let the application's login own the table, as it does when its migrations create it; without the guard a stale asynchronous save would be lost unnoticed. Run the generated migrations before the application starts, and let the application's login read the catalog. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-10` | The aggregate registered an event that is no domain event of it. | Annotate the event with @DomainEvent(aggregate = ...) naming this aggregate, and register it only on that aggregate. | `FIX_INPUT` |
| `E-SGR-SPR-11` | The event has no recording time. | Annotate the event's time field (an Instant) with @RecordedAt and set it once per business operation, so that a resend repeats it. | `FIX_INPUT` |
| `E-SGR-SPR-12` | The gateway refused the transaction because another one holds its idempotency key, and applied none of it. | Find the aggregates again and save the change on the stored version; never resend the refused transaction, and set the time of an event once per business operation, so that a true resend stays the same. | `FIND_AGAIN` |
| `E-SGR-SPR-13` | The gateway applied the transaction, but a statement that had to change a row changed none; the rest took effect. | Find the aggregates again and correct what the rest of the transaction changed, such as with a reversing booking. | `FIND_AGAIN` |
| `E-SGR-SPR-14` | The aggregate has asynchronous writes but no version, as a model released before ADR-35 can have. | Give the aggregate a version (an attribute with the kind aggregate version in model.md) and release the model again; until then save it with a client of a release that has the version. | `FIX_INPUT` |
| `E-SGR-SPR-15` | The outcome was asked through the gateway's own driver. | Read outcomes through the gateway's PostgreSQL protocol: connect the data source with PostgreSQL's JDBC driver to the gateway's PostgreSQL port, as asynchronous writes need. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-16` | A synchronous save lost its connection, or its commit was cancelled, before the database answered; the gateway may still apply it. | Find the aggregate again before saving it: save the change on the version you find; never send the same save again unread. | `FIND_AGAIN` |
| `E-SGR-SPR-17` | The gateway did not start to apply an asynchronous transaction before its deadline, and applied none of it. | Find the aggregates again and save them again, which these repositories send under a new key; or give asynchronous transactions a longer deadline (semantic-graph.async.deadline). | `FIND_AGAIN` |
| `E-SGR-SPR-18` | The deadline of asynchronous transactions is not at least a millisecond. | Give the deadline as a positive duration, such as semantic-graph.async.deadline=30s. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-19` | The gateway refused the transaction when it applied it, and applied none of it: one of its aggregates was deleted meanwhile, or its identity is a deleted aggregate's. | Do not save the deleted aggregate again: find what is stored, and give a new aggregate a new identity. | `FIND_AGAIN` |
| `E-SGR-SPR-20` | The aggregate is append-only: a save of one already stored, a delete, or a transaction the gateway refused when it applied it because it changed or deleted one. | Never change or delete an append-only aggregate, and never give two of them the same identity: record a new aggregate that names the one it corrects. | `FIX_INPUT` |
| `E-SGR-SPR-21` | Leaving a separate application login only inserts and reads of the append-only aggregates failed. | Let the migration login (spring.flyway.user) own the tables of the semantic model, as it does when its migrations create them, and give the application's login USAGE on their schema. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-23` | An aggregate with asynchronous writes was deleted without a time: it registered no closing event and `delete` named no time; nothing was sent. | Register a closing event whose @RecordedAt field holds the time, or call delete(aggregate, at) with a time chosen once per business operation, so that a resend repeats it. | `FIX_INPUT` |
| `E-SGR-SPR-24` | A table of an aggregate with asynchronous writes has no version guard of this library's version; the repositories create none themselves. | Run the generated migration of this library's version (V<n>__semantic_graph_<major>_<minor>.sql) through Flyway before the application starts; rebuild the client so its build writes that migration when the library changed. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-25` | The pool's lifetime of a connection is not below the lifetime of the workspace client's tokens, so the gateway would end sessions under running transactions. | Set semantic-graph.gateway.max-lifetime below <token lifetime>, or leave it unset. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-26` | The token endpoint of the workspace's client does not answer. | Check that Keycloak runs and the setting semantic-graph.gateway.token-endpoint; open connections go on, and a new one is tried again later. | `RETRY` |
| `E-SGR-SPR-27` | The token endpoint refused the workspace's client: it is disabled, or its secret changed. | Check the client in Keycloak and the Secret workspace-client the application reads its settings from; the application retries in <seconds> seconds. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-28` | The setting semantic-graph.connection names one connection, and the data source reaches the other. | Point the JDBC URL at the <configured connection>, or set semantic-graph.connection to <the reached connection> (or leave it out). | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-29` | The setting semantic-graph.connection is neither gateway nor database. | Set it to gateway or database, or leave it out to let the library tell the connection at start. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-30` | The repositories cannot tell their connection: the data source gives no connection at start. | Check the data source's JDBC URL, login, and network, and start the application again once it connects. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-31` | The migrations were generated for one database, and the application starts on another. | Generate the migrations for the database the application uses (the migration goal's parameter database), or set semantic-graph.database to the database they were generated for. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-32` | The database has no Apache AGE, so the property graph cannot be created. | Install Apache AGE on the database server, run CREATE EXTENSION age in the database, and load it with shared_preload_libraries or session_preload_libraries = 'age'. | `FIX_DEPLOYMENT` |
| `E-SGR-SPR-33` | A semantic query follows a relationship up to more steps than the limit. | Give a maximum of at most <limit>, none to follow it any number of steps within the statement timeout, or raise semantic-graph.query.max-path-length. | `FIX_INPUT` |
| `E-SGR-SPR-34` | A semantic query answers more rows than the limit. | Narrow it with a filter or a maximum number of steps, or raise semantic-graph.query.max-rows. | `FIX_INPUT` |
| `E-SGR-SPR-35` | A semantic query with a path ran past the statement timeout. | Narrow it with a filter or a maximum number of steps, or raise semantic-graph.query.statement-timeout. | `FIX_INPUT` |
| `E-SGR-SPR-22` | The aggregate has a value that its attribute does not allow; nothing was sent. | Set <attribute> to one of <values>, or add the value to the attribute's allowed values in a new version of the semantic model. | `FIX_INPUT` |
| `E-SGR-SQL-1` | A native query cannot be read as SQL. | Write one SELECT statement in the SQL of PostgreSQL. | none (the build) |
| `E-SGR-SQL-2` | A native query is not a SELECT. | Write the aggregates through the library; a native query only reads. | none (the build) |
| `E-SGR-SQL-3` | A native query names a table the semantic model does not have. | Name a table of the model: <tables>. | none (the build) |
| `E-SGR-SQL-4` | A native query names a column the semantic model does not have. | Name a column of the model, or add the attribute to the concept first. | none (the build) |
| `E-SGR-SQL-5` | A native query has a value written into its SQL. | Pass the value as a named parameter, such as :kind, so it is bound and never part of the SQL. | none (the build) |
| `E-SGR-SQL-6` | The version guard of the table refused a stale save when the gateway applied it; the client reads it in the message of `E-SGR-SPR-7`. | Find it again, apply the change to what is stored, and save it again. | `FIND_AGAIN` |
| `E-SGR-SQL-7` | The version guard of the table refused a write of a deleted aggregate's tombstone, or an insert of its identity; the client reads it as `E-SGR-SPR-19`. | Find what is stored; give a new aggregate a new identity. | `FIND_AGAIN` |
| `E-SGR-SQL-8` | A native query reads a table that keeps deleted aggregates as tombstones without leaving them out. | Add the condition deleted_at IS NULL for the table <table>, or name its column deleted_at where the query means deleted aggregates. | none (the build) |
| `E-SGR-SQL-9` | The trigger of an append-only aggregate's table refused an update or delete; the client reads it as `E-SGR-SPR-20`. | Record a new aggregate that names the one it corrects. | `FIX_INPUT` |
| `E-SGR-SQL-10` | The chosen plugin was built against another version of semantic-graph-sql-spi than the library's. | Use a release of the plugin built for this library's semantic-graph-sql-spi, or the library's release the plugin was built for. | `FIX_DEPLOYMENT` |
| `E-SGR-SQL-11` | No plugin on the class path generates the SQL of the database. | Add the plugin of the database as a dependency of the application and of semantic-graph-maven-plugin, or set semantic-graph.database to the database of a plugin on the class path. | `FIX_DEPLOYMENT` |
| `E-SGR-SQL-12` | The class path has two plugins for one database. | Keep one plugin of the database on the class path: remove the other dependency. | `FIX_DEPLOYMENT` |
