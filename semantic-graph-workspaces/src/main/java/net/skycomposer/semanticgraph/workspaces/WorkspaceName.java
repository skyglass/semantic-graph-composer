package net.skycomposer.semanticgraph.workspaces;

import java.util.regex.Pattern;

import net.skycomposer.semanticgraph.model.ErrorMessage;
import net.skycomposer.semanticgraph.model.SemanticGraphException;

/**
 * The name of a workspace, its slug, and the names it gives its schema, its role, and its namespace: a slug of lowercase
 * letters, digits, and hyphens, starting with a letter, not ending with a hyphen, at most 40 characters. Since a slug
 * has no underscore, two slugs never give one schema name.
 *
 * @param slug the slug, such as {@code ada} or {@code north-sea}
 */
public record WorkspaceName(String slug) {
    private static final Pattern SLUG = Pattern.compile("[a-z]([a-z0-9-]{0,38}[a-z0-9])?");

    /** Refuses a slug that breaks the rules. */
    public WorkspaceName {
        if (slug == null || !SLUG.matcher(slug).matches()) {
            throw new SemanticGraphException(ErrorMessage.of("E-SGR-WSP-1", "The workspace name '" + slug
                    + "' breaks the rules of a workspace name.", "Use lowercase letters, digits, and hyphens, start "
                    + "with a letter, end with a letter or a digit, and use at most 40 characters."));
        }
    }

    /**
     * The name a person's workspace gets from their e-mail address: its local part, lowercased, every other character a
     * hyphen, trimmed, at most 36 characters; the n-th choice adds {@code -n}, so a taken name gives the next one.
     *
     * @param email  the person's e-mail address
     * @param choice 1 for the first choice, 2 for the second, and so on
     * @return the name
     */
    public static WorkspaceName fromEmail(final String email, final int choice) {
        final int at = email.indexOf('@');
        final String local = (at < 0 ? email : email.substring(0, at)).toLowerCase(java.util.Locale.ROOT);
        String base = local.replaceAll("[^a-z0-9]+", "-").replaceAll("^[-0-9]+", "").replaceAll("-+$", "");
        if (base.isEmpty()) {
            base = "workspace";
        }
        if (base.length() > 36) {
            base = base.substring(0, 36).replaceAll("-+$", "");
        }
        return new WorkspaceName(choice == 1 ? base : base + "-" + choice);
    }

    /** @return the schema and the role of the workspace, {@code ws_<slug>} with its hyphens as underscores */
    public String schema() {
        return "ws_" + this.slug.replace('-', '_');
    }

    /** @return the namespace of the workspace, {@code ws-<slug>} */
    public String namespace() {
        return "ws-" + this.slug;
    }
}
