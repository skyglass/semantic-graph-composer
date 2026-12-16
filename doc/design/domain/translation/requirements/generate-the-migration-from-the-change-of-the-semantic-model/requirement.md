# Generate the Migration from the Change of the Semantic Model

`req~generate-the-migration-from-the-change-of-the-semantic-model~1`

The build must compare the compiled semantic model with the deployed one and write a Flyway migration with only the difference. A change is safe in steps, like a deprecation in a programming language: an addition is compatible; an element to be removed or replaced is first deprecated (Java's `@Deprecated(since = ..., forRemoval = true)`), which keeps its column and warns every client that still uses it at compile time; only a later breaking version removes it. The client must fix every use of a deprecated element before the version that removes it: the build records in the deployed model which deprecated elements the client still uses, and fails a version that removes an element the deployed version still used, as it fails a removal, rename, or type change of an element that the deployed model has not deprecated.

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
