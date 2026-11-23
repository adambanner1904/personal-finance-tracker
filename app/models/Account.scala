package models

case class Account(
  id: Long,
  institutionId: Long,
  name: String,
  category: Option[Category],
  archivedAt: Option[Time],
  createdAt: Time,
  updatedAt: Time,
)