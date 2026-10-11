package services

import models.db.Transactor
import persistence.AccountRepository

import javax.inject.{Inject, Singleton}

@Singleton
class SnapshotService @Inject() (
  val xa: Transactor,
  accountRepo: AccountRepository,
)

  