package net.skycomposer.semanticgraph.translator.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.SemanticGraphException;
import net.skycomposer.semanticgraph.translator.ModelBuilder;
import net.skycomposer.semanticgraph.translator.SemanticGraphTranslator;
import net.skycomposer.semanticgraph.translator.graph.GraphSchemaTranslator;
import net.skycomposer.semanticgraph.model.query.GraphQuery;
import net.skycomposer.semanticgraph.model.query.PathLength;
import net.skycomposer.semanticgraph.model.query.SemanticQuery;
import net.skycomposer.semanticgraph.sql.spi.SqlQuery;
import net.skycomposer.semanticgraph.sql.postgresql.PostgresqlDatabase;

/**
 * The glue of {@code relational-schema-translator}, {@code graph-schema-translator}, and
 * {@code semantic-query-translator}: the scenarios build a semantic model and read what the translators make of it.
 */
public class TranslationSteps {
    private ModelBuilder model = new ModelBuilder();
    private SemanticQuery query;
    private List<String> statements;
    private String graph;
    private SqlQuery sql;
    private SemanticGraphException sqlRefusal;
    private GraphQuery cypher;

    @Given("the aggregate {string} with identity {string} and attribute {string} of type {string}")
    public void anAggregate(final String name, final String identity, final String attribute, final String type) {
        this.model.aggregate(name, identity, attribute, type);
    }

    @Given("the aggregate {string} with identity {string} and attribute {string} of type {string} with the values {string} and {string}")
    public void anEnumeration(final String name, final String identity, final String attribute, final String type,
            final String first, final String second) {
        this.model.enumeration(name, identity, attribute, type, List.of(first, second));
    }

    @Given("the value object {string} with attribute {string} of type {string}")
    public void aValueObject(final String name, final String attribute, final String type) {
        this.model.valueObject(name, attribute, type);
    }

    @Given("the relationship {string} from {string} to many {string}")
    public void aRelationshipToMany(final String name, final String source, final String target) {
        this.model.relation(name, source, target, Cardinality.MANY, false);
    }

    @Given("the relationship {string} from {string} to one {string}")
    public void aRelationshipToOne(final String name, final String source, final String target) {
        this.model.relation(name, source, target, Cardinality.OPTIONAL, false);
    }

    @Given("the transitive relationship {string} from {string} to one {string}")
    public void aTransitiveRelationship(final String name, final String source, final String target) {
        this.model.relation(name, source, target, Cardinality.OPTIONAL, true);
    }

    @Given("the symmetric relationship {string} from {string} to many {string}")
    public void aSymmetricRelationship(final String name, final String source, final String target) {
        this.model.symmetric(name, source, target, Cardinality.MANY);
    }

    @Given("the shop model where a {string} placed many {string} and an {string} contains many {string}")
    public void theShopModel(final String customer, final String order, final String sameOrder, final String product) {
        this.model = ModelBuilder.shop();
    }

    @Given("the query starts at {string} where {string} is {string}")
    public void theQueryStarts(final String concept, final String attribute, final String value) {
        this.query = SemanticQuery.from(concept).where(attribute, value);
    }

    @Given("the query follows {string}")
    public void theQueryFollows(final String relation) {
        this.query = this.query.follow(relation);
    }

    @Given("the query follows {string} from {int} to {int} steps")
    public void theQueryFollowsBetween(final String relation, final int minimum, final int maximum) {
        this.query = this.query.follow(relation, PathLength.between(minimum, maximum));
    }

    @Given("the query follows {string} any number of steps")
    public void theQueryFollowsAnyNumber(final String relation) {
        this.query = this.query.follow(relation, PathLength.anyNumber());
    }

    @Given("the query follows {string} and then {string}")
    public void theQueryFollowsTwo(final String first, final String second) {
        this.query = this.query.follow(first).follow(second);
    }

    @Given("the query selects {string}")
    public void theQuerySelects(final String attribute) {
        this.query = this.query.select(attribute);
    }

    // [at -> scn~translation.relational-schema-translator-translates-an-aggregate-into-a-table~1]
    // [at -> scn~translation.relational-schema-translator-translates-a-relationship-to-many-into-a-link-table~1]
    // [at -> scn~translation.relational-schema-translator-keeps-a-value-object-in-a-json-column~1]
    @When("the semantic model is translated into relational tables")
    public void translateIntoTables() {
        this.statements = new PostgresqlDatabase().relationalSchema(this.model.build(), Optional.empty());
    }

    // [at -> scn~translation.graph-schema-translator-translates-concepts-into-vertex-and-edge-labels~1]
    @When("the semantic model is translated into the property graph {string}")
    public void translateIntoTheGraph(final String graphName) {
        this.graph = graphName;
        this.statements = new GraphSchemaTranslator(new PostgresqlDatabase().dialect(), graphName).translate(this.model.build());
    }

    // [at -> scn~translation.semantic-query-translator-translates-a-path-query-into-sql-joins~1]
    // [at -> scn~translation.transitive-query-translator-translates-a-path-of-any-length-into-the-reached-set~1]
    // [at -> scn~translation.transitive-query-translator-bounds-a-path-by-its-maximum~1]
    // [at -> scn~translation.transitive-query-translator-refuses-a-path-that-starts-after-the-first-step~1]
    // [at -> scn~translation.transitive-query-translator-follows-a-symmetric-relationship-both-ways~1]
    @When("the query is translated into SQL")
    public void translateIntoSql() {
        this.sqlRefusal = catchThrowableOfType(SemanticGraphException.class,
                () -> this.sql = translator().toSql(this.query));
    }

    // [at -> scn~translation.semantic-query-translator-translates-a-path-query-into-a-cypher-pattern~1]
    @When("the query is translated into Cypher")
    public void translateIntoCypher() {
        this.cypher = translator().toCypher(this.query);
    }

    // [at -> scn~translation.semantic-query-translator-follows-a-transitive-relationship-in-sql-and-in-the-graph~1]
    @When("the query is translated into SQL and into Cypher")
    public void translateIntoBoth() {
        this.sql = translator().toSql(this.query);
        this.cypher = translator().toCypher(this.query);
    }

    @Then("the table {string} has the primary key {string} of type {string} and the column {string} of type {string}")
    public void theTableHasItsColumns(final String table, final String key, final String keyType, final String column,
            final String columnType) {
        assertThat(createTable(table)).contains("\"" + key + "\" " + keyType + " PRIMARY KEY",
                "\"" + column + "\" " + columnType);
    }

    @Then("the link table {string} has the columns {string} and {string} as its primary key")
    public void theLinkTable(final String table, final String source, final String target) {
        assertThat(createTable(table)).contains("\"" + source + "\" TEXT NOT NULL", "\"" + target + "\" TEXT NOT NULL",
                "PRIMARY KEY (\"" + source + "\", \"" + target + "\")");
    }

    @Then("no table has a foreign key")
    public void noForeignKey() {
        assertThat(this.statements).noneMatch(statement -> statement.contains("REFERENCES"));
    }

    @Then("the table {string} has the column {string} of type {string}")
    public void theTableHasTheColumn(final String table, final String column, final String type) {
        assertThat(createTable(table)).contains("\"" + column + "\" " + type);
    }

    // [at -> scn~translation.relational-schema-translator-checks-the-values-of-an-enumeration~1]
    @Then("the table {string} has the check {string} that allows only {string} and {string} in {string}")
    public void theTableChecksTheValues(final String table, final String check, final String first,
            final String second, final String column) {
        assertThat(createTable(table)).contains("CONSTRAINT \"" + check + "\" CHECK (\"" + column + "\" IN ('" + first
                + "', '" + second + "'))");
    }

    @Then("no table is created for {string}")
    public void noTable(final String table) {
        assertThat(this.statements).noneMatch(statement -> statement.contains("TABLE IF NOT EXISTS \"" + table + "\""));
    }

    @Then("the graph {string} is created only when it does not exist")
    public void theGraphIsCreatedOnce(final String graphName) {
        assertThat(this.statements.getFirst()).startsWith("SELECT ag_catalog.create_graph('" + graphName + "')")
                .contains("WHERE NOT EXISTS");
    }

    @Then("it has the vertex labels {string} and {string} and the edge label {string}")
    public void theLabels(final String first, final String second, final String edge) {
        assertThat(this.statements).anySatisfy(s -> assertThat(s).contains("create_vlabel('" + this.graph + "', '" + first + "')"))
                .anySatisfy(s -> assertThat(s).contains("create_vlabel('" + this.graph + "', '" + second + "')"))
                .anySatisfy(s -> assertThat(s).contains("create_elabel('" + this.graph + "', '" + edge + "')"));
    }

    @Then("the SQL joins {string} through {string} to {string} and through {string} to {string}")
    public void theSqlJoins(final String start, final String firstLink, final String middle, final String secondLink,
            final String end) {
        assertThat(this.sql.statement()).contains("FROM \"" + start + "\" t0",
                "JOIN \"" + firstLink + "\" l1 ON l1.\"source_id\" = t0.\"customer_id\"",
                "JOIN \"" + middle + "\" t1 ON t1.\"order_id\" = l1.\"target_id\"",
                "JOIN \"" + secondLink + "\" l2 ON l2.\"source_id\" = t1.\"order_id\"",
                "JOIN \"" + end + "\" t2 ON t2.\"product_id\" = l2.\"target_id\"");
    }

    @Then("it filters the column {string} of {string} with the parameter {string} and selects {string}")
    public void theSqlFilters(final String column, final String table, final String value, final String attribute) {
        assertThat(this.sql.statement()).contains("WHERE t0.\"" + column + "\" = ?")
                .startsWith("SELECT DISTINCT t2.\"" + attribute + "\" AS \"" + attribute + "\"");
        assertThat(this.sql.parameters()).containsExactly(value);
    }

    @Then("the Cypher matches {string}")
    public void theCypherMatches(final String pattern) {
        assertThat(this.cypher.cypher()).startsWith("MATCH " + pattern);
    }

    @Then("it filters {string} with {string} equal to {string} and returns {string}")
    public void theCypherFilters(final String condition, final String parameter, final String value,
            final String returned) {
        assertThat(this.cypher.cypher()).contains("WHERE " + condition, "RETURN DISTINCT " + returned);
        assertThat(this.cypher.parameters()).containsEntry(parameter, value);
    }

    @Then("the SQL is a recursive query over {string}.{string} that keeps the reached identities with {string}")
    public void theSqlIsRecursive(final String table, final String column, final String union) {
        assertThat(this.sqlRefusal).isNull();
        assertThat(this.sql.statement()).startsWith("WITH RECURSIVE ")
                .contains("\"" + column + "\" AS target_id FROM \"" + table + "\"", " " + union + " SELECT ")
                .doesNotContain("UNION ALL");
    }

    @Then("it filters with the parameter {string} and selects {string} of the reached {string}")
    public void theRecursiveSqlFilters(final String value, final String attribute, final String table) {
        assertThat(this.sql.statement()).contains("SELECT DISTINCT t.\"" + attribute + "\" AS \"" + attribute + "\" FROM \""
                + table + "\" t JOIN ");
        assertThat(this.sql.parameters()).containsExactly(value);
    }

    @Then("the SQL is a recursive query that stops after {int} steps")
    public void theSqlStops(final int maximum) {
        assertThat(this.sqlRefusal).isNull();
        assertThat(this.sql.statement()).startsWith("WITH RECURSIVE ").contains("WHERE r.depth < " + maximum);
    }

    @Then("the translation is refused with {string}")
    public void theTranslationIsRefused(final String code) {
        assertThat(this.sqlRefusal).isNotNull();
        assertThat(this.sqlRefusal.code()).isEqualTo(code);
    }

    @Then("the SQL reads the link table {string} from {string} to {string} and from {string} to {string}")
    public void theSqlReadsBothWays(final String table, final String source, final String target,
            final String reverseSource, final String reverseTarget) {
        assertThat(this.sqlRefusal).isNull();
        assertThat(this.sql.statement()).contains(
                "SELECT \"" + source + "\" AS source_id, \"" + target + "\" AS target_id FROM \"" + table + "\"",
                "SELECT \"" + reverseSource + "\" AS source_id, \"" + reverseTarget + "\" AS target_id FROM \"" + table + "\"");
    }

    private SemanticGraphTranslator translator() {
        return new SemanticGraphTranslator(this.model.build(), new PostgresqlDatabase(), Optional.empty(), "shop_graph");
    }

    private String createTable(final String table) {
        return this.statements.stream().filter(s -> s.startsWith("CREATE TABLE IF NOT EXISTS \"" + table + "\""))
                .findFirst().orElseThrow(() -> new AssertionError("No table " + table + " in " + this.statements));
    }
}
