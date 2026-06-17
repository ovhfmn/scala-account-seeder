package seeder

import cats.effect.IO
import org.http4s.client.Client
import org.http4s.{Method, Request, Status, Uri}
import org.typelevel.log4cats.Logger
import io.circe.generic.auto.deriveEncoder
import io.circe.syntax.EncoderOps
import org.http4s.circe.CirceEntityEncoder.circeEntityEncoder
import seeder.SeedResult.{AlreadyExists, Created, Failed}

/** Outbound HTTP client for the Account Service
 *
 * Knows only about public API contract.
 *
 * Result type: SeedResult, not IO[Unit], because the caller
 * needs to produce meaningfull summary statistics
 * at the end of the run - success/duplicates/hard failres.
 */
final class AccountClient(client: Client[IO],
                          baseUri: Uri
                         )(using logger: Logger[IO]) {

  /** Attempt to create one account
   *
   * @return [[SeedResult]] - success, duplicate (409), or failure
   */
  def createAccount(row: CardRow): IO[SeedResult] = {
    val body = CreateAccountRequest(
      id = row.clientId,
      balance = row.initialBalance,
      overdraftLimit = row.overdraftLimit
    )

    val request = Request[IO](
      method = Method.POST,
      uri = baseUri / "accounts"
    ).withEntity(body.asJson)

    client.run(request).use { response =>
      response.status match {
        case Status.Created | Status.Ok =>
          logger.info(s"[OK] ${row.clientId} seeded (balance=${row.initialBalance})") >>
            IO.pure(Created)

        case Status.Conflict =>
          logger.debug(s"[SKIP] ${row.clientId} already exists") >>
            IO.pure(AlreadyExists)

        case other =>
          response.bodyText.compile.string.flatMap { body =>
            logger.warn(s"[FAIL] ${row.clientId} -> HTTP ${other.code}: $body") >>
              IO.pure(Failed(s"HTTP ${other.code}: $body"))
          }
      }
    }
  }
}

/**
 * Wire format for POST /account
 *
 * Field names must match the Account Service's expected JSON keys exactly.
 */
private final case class CreateAccountRequest
(
  id: String,
  balance: BigDecimal,
  overdraftLimit: BigDecimal
)


enum SeedResult:
  case Created
  case AlreadyExists
  case Failed(reason: String)