package models

case class SnapshotBalance(
  accountId: Long,
  institutionName: String,
  accountName: String,
  balance: BigDecimal,
)

case class SnapshotDetail(snapshot: Snapshot, entries: List[SnapshotBalance]):
  def total: BigDecimal = entries.map(_.balance).sum
