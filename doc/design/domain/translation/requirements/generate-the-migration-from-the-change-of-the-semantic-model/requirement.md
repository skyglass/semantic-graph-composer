# Generate the Migration from the Change of the Semantic Model

`req~generate-the-migration-from-the-change-of-the-semantic-model~1`

The build must compare the compiled semantic model with the model of the application's last earlier release and write a Flyway migration with only the difference, which the application applies through its data source, so through the gateway. A change is safe in steps, like a deprecation in a programming language: an addition is compatible; an element to be removed or replaced is first deprecated (Java's `@Deprecated(since = ..., forRemoval = true)`), which keeps its column, marks it `owl:deprecated`, and warns every client that still uses it at compile time; only a later release removes it, as a new major model version. The build refuses a removal, rename, or type change of an element the released model has not deprecated, and an addition the stored rows cannot satisfy, each with an error code that names the element and what to do instead; it refuses a released migration that changed. The client must fix every use of a deprecated element before the release that removes it, and the build fails a release that removes an element the deployed release still used, naming the client code to fix.

Status: proposed

Covers:
- `feat~translation~1`

Needs: scn
