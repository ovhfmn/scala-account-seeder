package seeder

import cats.effect.IO
import fs2.io.file.{Files, Path}
import fs2.{Stream, text}

/** Streams rows from a CSV file
 *
 * Design decision: header lookup by column's name.
 *
 * Malformed rows are logged and skipped.
 * Seeding procces continues.
 */
object CsvParser {

  /** Expected CSV columns:
   * - client_id
   * - credit_limit
   */
  def streamRows(path: String): Stream[IO, CardRow] = {
    Files[IO]
      .readAll(Path(path))
      .through(text.utf8.decode)
      .through(text.lines)
      .filter(_.trim.nonEmpty)
      .pull
      .uncons1
      .flatMap {
        // Empty file - nothing to seed
        case None => fs2.Pull.done

        case Some((headerLine, rest)) =>
          val headers = headerLine.split(",").map(_.trim.toLowerCase).toVector
          val clientIdIdx = headers.indexOf("client_id")
          val creditLimitIdx = headers.indexOf("credit_limit")

          if (clientIdIdx < 0 || creditLimitIdx < 0)
            fs2.Pull.raiseError[IO](
              new IllegalArgumentException(
                s"cards_data.csv is missing required columns. " +
                  s"Found: ${headers.mkString(", ")}. " +
                  s"Required: client_id, credit_limit"
              )
            )
          else {
            rest
              .evalMapFilter { line =>
                parseRow(line, clientIdIdx, creditLimitIdx)
              }
              .pull
              .echo
          }
      }
      .stream
  }

  private def parseRow(
                        line: String,
                        clientIdIdx: Int,
                        creditLimitIdx: Int
                      ): IO[Option[CardRow]] = IO {
    val cols = line.split(",").map(_.trim)

    val result = for {
      clientId <- cols.lift(clientIdIdx).filter(_.nonEmpty)
      creditLimitStr <- cols.lift(creditLimitIdx).filter(_.nonEmpty)
      creditLimit <- scala.util.Try(BigDecimal(creditLimitStr.replaceAll("[\",$]", ""))).toOption
    } yield {

      CardRow(clientId, creditLimit)
    }

    // None here means the row was skipped
    result
  }
}
