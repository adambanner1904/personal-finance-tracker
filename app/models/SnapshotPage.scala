package models

case class SnapshotPage(rows: List[SnapshotSummary], page: Int, hasNext: Boolean):
  def hasPrevious: Boolean = page > 1

object SnapshotPage:
  val pageSize: Int = 20
