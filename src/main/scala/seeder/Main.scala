package seeder

import cats.effect.{ExitCode, IO, IOApp, Resource}
import org.http4s.Uri
import org.http4s.ember.client.EmberClientBuilder
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

/** ENtry point for the card seeder tool
 *
 * Usage: sbt "runMain Main <csv-path> [account-service-url] [paralllism]"
 *
 * Example: sbt "runMain Main data/cards_data.csv http://localhost:8081 8"
 *
 * Defaults: sbt "runMain Main http://localhost:8081 4"
 *
 * Exit codes:
 * 0 - all rows created or already existed
 * 1 - one or more rows failed
 * 2 - bad arguments or unreachable serice
 */
object Main extends IOApp {
  override def run(args: List[String]): IO[ExitCode] = {
    given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

    args match {
      case Nil =>
        logger.error("Usage: seeder.Main <csv-path> [account-service-url] [parallelism]") >>
          IO.pure(ExitCode(2))

      case csvPath :: rest =>
        val serviceUrl = rest.headOption.getOrElse("http://localhost:8081")
        val parallelism = rest.drop(1).headOption.flatMap(_.toIntOption).getOrElse(4)

        Uri.fromString(serviceUrl) match
          case Left(err) =>
            logger.error(s"Invalid service URL '$serviceUrl': $err") >> IO.pure(ExitCode(2))

          case Right(uri) =>
            resource(uri).use { seeder =>
              seeder.seed(csvPath, parallelism).map { summary =>
                if (summary.hasFailures)
                  ExitCode(1)
                else
                  ExitCode.Success
              }
            }
    }
  }

  /** Acquires and releases the Ember HTTP client */
  private def resource(baseUri: Uri)(using Logger[IO]): Resource[IO, AccountSeeder] = {
    EmberClientBuilder
      .default[IO]
      .build
      .map { httpClient =>
        val accountClient = AccountClient(httpClient, baseUri)
        AccountSeeder(accountClient)
      }
  }
}
