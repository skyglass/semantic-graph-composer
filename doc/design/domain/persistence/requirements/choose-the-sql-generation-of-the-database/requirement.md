# Choose the SQL Generation of the Database

`req~choose-the-sql-generation-of-the-database~1`

A client application must get its statements and migrations from the plugin of the database it uses, found on its class
path: by its configured database, the only plugin there, or the database its connection reports. The start must be
refused when no plugin or two plugins generate the database's SQL, when a plugin was built against another version of
the plugin interface, and when the migrations were generated for another database.

Status: proposed

Covers:
- `feat~persistence~1`

Needs: scn
