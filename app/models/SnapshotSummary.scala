package models

import java.time.LocalDate

case class SnapshotSummary(id: Long, date: LocalDate, total: BigDecimal)
