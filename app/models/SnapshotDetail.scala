package models

case class SnapshotBalance(
  accountId: Long,
  institutionName: String,
  accountName: String,
  balance: BigDecimal,
  category: Option[Category],
)

case class SnapshotDetail(snapshot: Snapshot, entries: List[SnapshotBalance]):
  def total: BigDecimal = entries.map(_.balance).sum

  def unclassifiedAccounts: List[SnapshotBalance] =
    entries.filter(_.category.isEmpty).distinctBy(_.accountId)

  def categoryTotals: Option[List[(Category, BigDecimal)]] =
    Option.when(unclassifiedAccounts.isEmpty) {
      Category.values.toList.map { category =>
        category -> entries.filter(_.category.contains(category)).map(_.balance).sum
      }
    }
