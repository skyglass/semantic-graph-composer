package net.skycomposer.semanticgraph.maven;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * The machine-read parts of a {@code model.md}: its ontology, its concept table, its rules, and its events
 * ({@code doc/design/domain/semantic-model/model.md}, "The format of a domain model").
 *
 * @param file      the file it was read from
 * @param namespace the ontology's namespace, when the file names it
 * @param prefix    the ontology's prefix, possibly empty
 * @param concepts  the rows of the concept table, in file order
 * @param rules     the rules, in file order
 * @param events    the events, in file order
 */
public record DomainModel(Path file, Optional<String> namespace, String prefix, List<ConceptRow> concepts,
        List<RuleRow> rules, List<EventRow> events) {
    /** The kind of a concept. */
    public enum Kind {
        /** An aggregate root. */
        AGGREGATE,
        /** An entity inside an aggregate. */
        ENTITY,
        /** A value object. */
        VALUE_OBJECT,
        /** A concept of the taxonomy, without storage. */
        CONCEPT
    }

    /** How many targets a relationship has. */
    public enum Multiplicity {
        /** Exactly one. */
        ONE,
        /** None or one. */
        OPTIONAL,
        /** Any number. */
        MANY
    }

    /**
     * A row of the concept table.
     *
     * @param name                the concept
     * @param kind                its kind
     * @param asynchronousWrites  whether its writes are asynchronous
     * @param appendOnly          whether it is only inserted, never changed or deleted
     * @param identity            its identity
     * @param attributes          its attributes
     * @param relationships       its relationships
     * @param broader             its broader concepts
     * @param definition          its definition, possibly empty
     * @param line                the row's line in the file
     */
    public record ConceptRow(String name, Kind kind, boolean asynchronousWrites, boolean appendOnly,
            Optional<Field> identity, List<Field> attributes, List<RelationshipCell> relationships, List<String> broader, String definition,
            int line) {
    }

    /**
     * An identity, attribute, or event field.
     *
     * @param name     its name
     * @param datatype its datatype, one of the names of {@code Datatype}
     * @param required whether it is required
     * @param deprecatedSince the version since which it is deprecated for removal; empty when it is not
     * @param replacedBy      the member that replaces it; empty when it has none
     * @param aggregateVersion whether it is the aggregate's version ({@code , aggregate version})
     * @param recordingTime    whether it is an event's recording time ({@code , recording time})
     * @param values           its allowed values ({@code , one of basic | premium}); empty when any value is allowed
     * @param deprecatedValues the allowed values marked {@code (deprecated)}
     */
    public record Field(String name, String datatype, boolean required, String deprecatedSince, String replacedBy,
            boolean aggregateVersion, boolean recordingTime, List<String> values, List<String> deprecatedValues) {
        /** Replaces a missing deprecation with empty strings and missing values with none. */
        public Field {
            deprecatedSince = deprecatedSince == null ? "" : deprecatedSince;
            replacedBy = replacedBy == null ? "" : replacedBy;
            values = values == null ? List.of() : List.copyOf(values);
            deprecatedValues = deprecatedValues == null ? List.of() : List.copyOf(deprecatedValues);
        }

        /**
         * A field without allowed values.
         *
         * @param name             its name
         * @param datatype         its datatype
         * @param required         whether it is required
         * @param deprecatedSince  the version since which it is deprecated for removal
         * @param replacedBy       the member that replaces it
         * @param aggregateVersion whether it is the aggregate's version
         * @param recordingTime    whether it is an event's recording time
         */
        public Field(final String name, final String datatype, final boolean required, final String deprecatedSince,
                final String replacedBy, final boolean aggregateVersion, final boolean recordingTime) {
            this(name, datatype, required, deprecatedSince, replacedBy, aggregateVersion, recordingTime, List.of(),
                    List.of());
        }

        /**
         * A field that is no recording time.
         *
         * @param name             its name
         * @param datatype         its datatype
         * @param required         whether it is required
         * @param deprecatedSince  the version since which it is deprecated for removal
         * @param replacedBy       the member that replaces it
         * @param aggregateVersion whether it is the aggregate's version
         */
        public Field(final String name, final String datatype, final boolean required, final String deprecatedSince,
                final String replacedBy, final boolean aggregateVersion) {
            this(name, datatype, required, deprecatedSince, replacedBy, aggregateVersion, false);
        }

        /**
         * A field that is no version.
         *
         * @param name            its name
         * @param datatype        its datatype
         * @param required        whether it is required
         * @param deprecatedSince the version since which it is deprecated for removal
         * @param replacedBy      the member that replaces it
         */
        public Field(final String name, final String datatype, final boolean required, final String deprecatedSince,
                final String replacedBy) {
            this(name, datatype, required, deprecatedSince, replacedBy, false);
        }
    }

    /**
     * A relationship of a concept.
     *
     * @param name         its name
     * @param multiplicity how many targets it has
     * @param target       the target concept
     * @param inverse      its inverse's name, possibly empty
     * @param symmetric    whether it holds both ways
     * @param transitive   whether it is transitive
     * @param deprecatedSince the version since which it is deprecated for removal; empty when it is not
     * @param replacedBy   the member that replaces it; empty when it has none
     */
    public record RelationshipCell(String name, Multiplicity multiplicity, String target, String inverse,
            boolean symmetric, boolean transitive, String deprecatedSince, String replacedBy) {
        /** Replaces a missing deprecation with empty strings. */
        public RelationshipCell {
            deprecatedSince = deprecatedSince == null ? "" : deprecatedSince;
            replacedBy = replacedBy == null ? "" : replacedBy;
        }
    }

    /**
     * A business rule.
     *
     * @param id        its OpenFastTrace domain item
     * @param concept   the concept it belongs to
     * @param statement what it says
     * @param line      its line in the file
     */
    public record RuleRow(String id, String concept, String statement, int line) {
    }

    /**
     * A domain event.
     *
     * @param name      the event
     * @param aggregate its aggregate
     * @param version   its version
     * @param fields    its fields
     * @param line      its line in the file
     */
    public record EventRow(String name, String aggregate, int version, List<Field> fields, int line) {
    }
}
