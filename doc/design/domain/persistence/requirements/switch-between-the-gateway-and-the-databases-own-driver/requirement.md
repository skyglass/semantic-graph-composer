# Switch between the Gateway and the Database's Own Driver

`req~switch-between-the-gateway-and-the-databases-own-driver~1`

A client application must run unchanged through SQL Gateway Composer and on the database's own JDBC driver straight
to the database, switched by its JDBC URL alone: the library tells which connection it has by one probe at start,
refuses a configured connection that disagrees, and writes the aggregates with asynchronous writes synchronously on the
database, with one warning that names them.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
