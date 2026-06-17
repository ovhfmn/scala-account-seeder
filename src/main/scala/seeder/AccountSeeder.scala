package seeder

import cats.effect.IO
import cats.effect.std.AtomicCell
import org.typelevel.log4cats.Logger
import seeder.SeedResult.{AlreadyExists, Created}

/** Orchestrates the one-tim account seeding run
 *
 * Concurrency: configurable via `parallelism`. Default is 4.
 *
 * The Account Serice uses optimistic locking; high parallelism
 * against the same accountId would cause conflicts, though
 * is not expected.
 *
 * The seeder does not fail fast. Every row is attempted. Failures are
 * counted and reported at th end. AccountClient returns AlreadyExists (409)
 * for duplicates, which are counted separately.
 */
final case class AccountSeeder(client: AccountClient
                              )(using logger: Logger[IO]) {

  def seed(csvPath: String, parallelism: Int): IO[SeedSummary] = {
    for {
      created <- AtomicCell[IO].of(0)
      skipped <- AtomicCell[IO].of(0)
      failed <- AtomicCell[IO].of(0)

      _ <- logger.info(s"Starting seed fom $csvPath (parallelism=$parallelism)")

      _ <- CsvParser
        .streamRows(csvPath)
        .parEvalMap(parallelism) { row =>
          client.createAccount(row).flatMap {
            case Created => created.update(_ + 1)
            case AlreadyExists => skipped.update(_ + 1)
            case SeedResult.Failed(_) => failed.update(_ + 1)
          }
        }
        .compile
        .drain

      c <- created.get
      s <- skipped.get
      f <- failed.get

      summary = SeedSummary(created = c, skipped = s, failed = f)
      _ <- logger.info(summary.report)
    } yield summary
  }
}

/** Summary of a completed seeding run */
final case class SeedSummary
(
  created: Int,
  skipped: Int,
  failed: Int
) {
  def report: String = s"Seed complete - created=$created skipped=$skipped failed=$failed"

  /** Non-zero exit signal. */
  def hasFailures: Boolean = failed > 0
}
