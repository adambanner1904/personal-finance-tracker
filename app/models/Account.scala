package models

case class Account(
  id: Long,
  institutionId: Long,
  name: String,
  archivedAt: Option[Time],
  createdAt: Time,
  updatedAt: Time,
)