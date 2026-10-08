package models

import java.time.{Instant, LocalDate}

case class Snapshot(
  id: Long,
  userId: Long,
  date: LocalDate,
  notes: Option[String],
  createdAt: Instant,
  updatedAt: Instant
)
