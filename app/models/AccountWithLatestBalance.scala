package models

case class AccountWithLatestBalance(
  account: Account,
  institutionName: String, 
  latestBalance: Option[BigDecimal]
)