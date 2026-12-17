package net.skycomposer.semanticgraph.sql.postgresql;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticModel;

/**
 * Checks a native analytical query against the relational schema of the semantic model before it ever runs: it must be
 * one {@code SELECT}, every table and column it names must be in the schema, and no value may be written into it, so
 * every value is a bound parameter (ADR-33).
 */
final class NativeQueryCheck {
    private final Map<String, Set<String>> tables;

    NativeQueryCheck(final SemanticModel model) {
        this.tables = RelationalSchemaTranslator.columns(model);
    }

    // [impl -> dsn~sql-generated-by-a-module-per-database~1]
    List<String> check(final String name, final String sql) {
        final Statement statement;
        try {
            statement = CCJSqlParserUtil.parse(sql);
        } catch (final JSQLParserException exception) {
            return List.of(ErrorMessage.of("E-SGR-SQL-1", "The native query " + name + " cannot be read as SQL: "
                    + firstLine(exception) + ".", "Write one SELECT statement in the SQL of PostgreSQL."));
        }
        if (!(statement instanceof Select)) {
            return List.of(ErrorMessage.of("E-SGR-SQL-2", "The native query " + name + " (line 1) is not a SELECT.",
                    "Write the aggregates through the library; a native query only reads."));
        }
        final Found found = new Found();
        found.find(statement);
        final List<String> problems = new ArrayList<>();
        final Set<String> known = new TreeSet<>();
        for (final String table : found.tables) {
            if (this.tables.containsKey(table)) {
                known.add(table);
            } else {
                problems.add(ErrorMessage.of("E-SGR-SQL-3", "The native query " + name + " (line " + line(sql, table)
                        + ") names the table " + table + ", which the semantic model does not have.",
                        "Name a table of the model: " + this.tables.keySet() + "."));
            }
        }
        final Set<String> columnsOfTheQuery = new TreeSet<>();
        known.forEach(table -> columnsOfTheQuery.addAll(this.tables.get(table)));
        for (final Column column : found.columns) {
            final String columnName = unquote(column.getColumnName());
            final Table qualifier = column.getTable();
            final String owner = qualifier == null || qualifier.getName() == null ? null
                    : found.aliases.getOrDefault(unquote(qualifier.getName()), unquote(qualifier.getName()));
            final boolean exists;
            if (owner == null) {
                exists = known.size() < found.tables.size() || columnsOfTheQuery.contains(columnName)
                        || found.selectAliases.contains(columnName);
            } else if (this.tables.containsKey(owner)) {
                exists = this.tables.get(owner).contains(columnName);
            } else {
                exists = true; // an unknown table, a common table expression, or a subquery: refused or unseen
            }
            if (!exists) {
                problems.add(ErrorMessage.of("E-SGR-SQL-4", "The native query " + name + " (line "
                        + line(sql, columnName) + ") names the column " + columnName + ", which "
                        + (owner == null ? "no table of the query has" : "the table " + owner + " does not have")
                        + " in the semantic model.",
                        "Name a column of the model, or add the attribute to the concept first."));
            }
        }
        for (final String value : found.values) {
            problems.add(ErrorMessage.of("E-SGR-SQL-5", "The native query " + name + " (line " + line(sql, value)
                    + ") has the value '" + value + "' written into its SQL.",
                    "Pass the value as a named parameter, such as :kind, so it is bound and never part of the SQL."));
        }
        return List.copyOf(new LinkedHashSet<>(problems));
    }

    private static String firstLine(final JSQLParserException exception) {
        final String message = String.valueOf(exception.getMessage());
        return message.lines().findFirst().orElse(message).strip();
    }

    private static int line(final String sql, final String word) {
        final Matcher matcher = Pattern.compile("(?i)(?<![\\w])" + Pattern.quote(word) + "(?![\\w])").matcher(sql);
        final int at = matcher.find() ? matcher.start() : 0;
        return (int) sql.substring(0, at).chars().filter(c -> c == '\n').count() + 1;
    }

    /** @return the last part of a possibly schema-qualified name, as PostgreSQL folds it */
    private static String unquote(final String identifier) {
        final String last = identifier.endsWith("\"")
                ? identifier.substring(identifier.lastIndexOf('"', identifier.length() - 2))
                : identifier.substring(identifier.lastIndexOf('.') + 1);
        return last.startsWith("\"") && last.endsWith("\"") && last.length() > 1 ? last.substring(1, last.length() - 1)
                : last.toLowerCase(Locale.ROOT);
    }

    /** Collects the tables with their aliases, the columns, the aliases of the selected items, and the literals. */
    private static final class Found extends TablesNamesFinder<Void> {
        private final Set<String> tables = new TreeSet<>();
        private final Map<String, String> aliases = new HashMap<>();
        private final List<Column> columns = new ArrayList<>();
        private final Set<String> selectAliases = new TreeSet<>();
        private final List<String> values = new ArrayList<>();

        void find(final Statement statement) {
            getTables(statement).forEach(table -> this.tables.add(unquote(table)));
        }

        @Override
        public <S> Void visit(final Table table, final S context) {
            if (table.getAlias() != null) {
                this.aliases.put(unquote(table.getAlias().getName()), unquote(table.getName()));
            }
            return super.visit(table, context);
        }

        @Override
        public <S> Void visit(final Column column, final S context) {
            this.columns.add(column);
            return super.visit(column, context);
        }

        @Override
        public <S> Void visit(final SelectItem<?> item, final S context) {
            if (item.getAlias() != null) {
                this.selectAliases.add(unquote(item.getAlias().getName()));
            }
            return super.visit(item, context);
        }

        @Override
        public <S> Void visit(final StringValue value, final S context) {
            this.values.add(value.getValue());
            return super.visit(value, context);
        }
    }
}
