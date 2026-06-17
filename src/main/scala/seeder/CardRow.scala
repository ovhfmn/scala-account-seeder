package seeder

import scala.math.BigDecimal.RoundingMode

/** Raw row parsed from CSV file
 *
 * Original CSV file
 * - contains credit_limit
 * - no salary, balance, or overdraft provided.
 * - Every customer could have more than one card. Before processing CSV file
 * credit_limit was pre-agregated across all the cards for this customer.
 */
case class CardRow private
(
  clientId: String,
  initialBalance: BigDecimal,
  overdraftLimit: BigDecimal
)

object CardRow {

  /** Aggregated credit limit is used to derive financial estimates:
   *
   * initialBalance = creditLimit / 3.5
   * overdraftLimit = initialBalance * 0.7
   *
   * These values are approximations used for downstream processing.
   *
   * @param clientId    identifier mapped 1:1 to accountId in the Account Service
   * @param creditLimit aggregated credit limit
   * @return [[CardRow]]
   */
  def apply(clientId: String, creditLimit: BigDecimal): CardRow = {
    val initialBalance = creditLimit./(3.5).setScale(2, RoundingMode.HALF_UP)
    val overdraftLimit = initialBalance.*(0.7).setScale(2, RoundingMode.HALF_UP)

    new CardRow(clientId, initialBalance, overdraftLimit)
  }
}
