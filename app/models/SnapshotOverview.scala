package models

case class SnapshotOverview(latest: Option[SnapshotDetail], previous: Option[SnapshotDetail]):
  def totalChange: Option[BigDecimal] = for
    current <- latest
    prior <- previous
  yield current.total - prior.total

  def categoryChanges: Option[List[(Category, BigDecimal)]] = for
    current <- latest.flatMap(_.categoryTotals)
    prior <- previous.flatMap(_.categoryTotals)
  yield current.map { (category, total) =>
    category -> (total - prior.toMap.apply(category))
  }

  def unclassifiedAccounts: List[SnapshotBalance] =
    (latest.toList ++ previous.toList).flatMap(_.unclassifiedAccounts).distinctBy(_.accountId)
