package net.skycomposer.moneytrail;

/**
 * The owner of an account as release 1 wrote it by hand. Release 2 deprecates the owner name for the beneficial owner
 * and still reads it here, so the build refuses a release 3 that removes it (ADR-23): a release that no longer reads
 * it comes first.
 */
public final class OwnerReport {
    /**
     * @param account an account
     * @return the owner name written when it was opened
     */
    // Deliberate for the demo: the use of the deprecated owner name that the next release must remove first.
    @SuppressWarnings("removal")
    public String ownerOf(final Account account) {
        return account.ownerName;
    }
}
