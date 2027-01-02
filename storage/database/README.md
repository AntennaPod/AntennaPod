# :storage:database

AntennaPod's main database, containing subscriptions and playback state (but not user settings).
Uses raw SQLite via `PodDBAdapter` (not Room); writes go through async `DBWriter`; reads use cursor-to-object mappers in the `mapper/` package.

For background integrity checks, use `DatabaseIntegrityChecker.check(context)` rather than querying the live adapter. Its read-only connection avoids the normal corruption handler, which can delete the database. Only `Result.OK` confirms a successful check.
