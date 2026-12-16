package net.skycomposer.semanticgraph.hibernate;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import net.skycomposer.semanticgraph.annotation.Cardinality;
import net.skycomposer.semanticgraph.model.Concept;
import net.skycomposer.semanticgraph.model.Relationship;
import net.skycomposer.semanticgraph.model.SemanticModel;
import net.skycomposer.semanticgraph.model.SemanticModels;
import net.skycomposer.semanticgraph.translator.Names;

/**
 * Marks every write of an aggregate with asynchronous writes with SQL Gateway Composer's leading
 * {@code /* sgc: async *}{@code /} comment (ADR-9). The gateway answers such a write once it is durable in its write
 * log and applies the buffered writes to the database in batches. The writes of its table and of its link tables are
 * marked; every other statement passes unchanged, and a statement that already leads with an {@code sgc:} comment keeps
 * it.
 *
 * <p>Hibernate creates it by its class name ({@code hibernate.session_factory.statement_inspector}), which loads the
 * semantic model from the class path, or the Spring Boot auto-configuration passes the model.
 */
public final class SemanticGraphStatementInspector implements StatementInspector {
    /** The leading comment that makes SQL Gateway Composer write a statement's transaction asynchronously. */
    public static final String ASYNCHRONOUS_MARKER = "/* sgc: async */ ";

    private static final long serialVersionUID = 1L;
    private static final Pattern LEADING_SGC_COMMENT = Pattern.compile("^\\s*/\\*\\s*sgc:",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WRITE = Pattern.compile("^\\s*(?:/\\*.*?\\*/\\s*)*"
            + "(?:insert\\s+into|update|delete\\s+from|merge\\s+into)\\s+"
            + "((?:\"[^\"]+\"|[\\w$]+)(?:\\s*\\.\\s*(?:\"[^\"]+\"|[\\w$]+))*)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final Set<String> asynchronousTables;

    /** Loads the semantic model from the class path of the current thread. */
    public SemanticGraphStatementInspector() {
        this(SemanticModels.load(Thread.currentThread().getContextClassLoader()));
    }

    /** @param model the semantic model of the application */
    public SemanticGraphStatementInspector(final SemanticModel model) {
        this.asynchronousTables = Set.copyOf(asynchronousTables(model));
    }

    /**
     * @param model a semantic model
     * @return the tables of its aggregates with asynchronous writes, with their link tables
     */
    public static Set<String> asynchronousTables(final SemanticModel model) {
        final Set<String> tables = new HashSet<>();
        for (final Concept concept : model.concepts()) {
            if (concept.asynchronousWrites()) {
                tables.add(Names.table(concept));
                for (final Relationship relation : concept.relations()) {
                    if (relation.cardinality() == Cardinality.MANY
                            && model.requireConcept(relation.target()).stored()) {
                        tables.add(Names.linkTable(concept, relation));
                    }
                }
            }
        }
        return tables;
    }

    /** @return the tables whose writes this inspector marks as asynchronous */
    public Set<String> asynchronousTableNames() {
        return this.asynchronousTables;
    }

    @Override
    // [impl -> dsn~asynchronous-writes-by-the-gateways-leading-marker~1]
    public String inspect(final String sql) {
        if (sql == null || LEADING_SGC_COMMENT.matcher(sql).find()) {
            return sql;
        }
        final Matcher write = WRITE.matcher(sql);
        if (!write.find()) {
            return sql;
        }
        final String qualified = write.group(1);
        final String table = qualified.substring(qualified.lastIndexOf('.') + 1).strip();
        final String name = table.startsWith("\"") ? table.substring(1, table.length() - 1)
                : table.toLowerCase(Locale.ROOT);
        return this.asynchronousTables.contains(name) ? ASYNCHRONOUS_MARKER + sql : sql;
    }
}
