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

  def totalPercentageChange: Option[BigDecimal] = for
    current <- latest
    prior <- previous
    change <- percentageChange(current.total, prior.total)
  yield change

  def categoryPercentageChanges: Map[Category, BigDecimal] = (
    for
      current <- latest.flatMap(_.categoryTotals)
      prior <- previous.flatMap(_.categoryTotals)
    yield
      val priorTotals = prior.toMap
      current.flatMap { (category, balance) =>
        percentageChange(balance, priorTotals(category)).map(category -> _)
      }.toMap
  ).getOrElse(Map.empty)

  private def percentageChange(current: BigDecimal, prior: BigDecimal): Option[BigDecimal] =
    Option.when(prior > 0)((current - prior) * 100 / prior)

  def unclassifiedAccounts: List[SnapshotBalance] =
    (latest.toList ++ previous.toList).flatMap(_.unclassifiedAccounts).distinctBy(_.accountId)
