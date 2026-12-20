package net.skycomposer.semanticgraph.gateway.repository;

import net.skycomposer.semanticgraph.annotation.Aggregate;
import net.skycomposer.semanticgraph.annotation.AggregateVersion;
import net.skycomposer.semanticgraph.annotation.Attribute;
import net.skycomposer.semanticgraph.annotation.Identity;

/** An aggregate whose tier is one of its allowed values, an enumeration (ADR-44). */
@Aggregate("Member")
public class Member {
    @Identity
    String memberId;
    @Attribute(values = { "basic", "premium" })
    String tier;
    @AggregateVersion
    long version;

    Member() {
    }

    Member(final String memberId, final String tier) {
        this.memberId = memberId;
        this.tier = tier;
    }
}
