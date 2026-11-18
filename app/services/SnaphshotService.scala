package services

import forms.snapshots.SnapshotFormData
import implicits.Repository.*
import models.{SnapshotCreationResult, SnapshotPage}
import models.db.Transactor
import persistence.SnapshotRepository

import javax.inject.{Inject, Singleton}

@Singleton
class SnapshotService @Inject() (implicit
  val xa: Transactor,
  snapshotRepo: SnapshotRepository,
):
  def list(userId: Long, page: Int): SnapshotPage =
    val requestedRows      = snapshotRepo.listPage(userId, page).execute
    val (rows, actualPage) =
      if page > 1 && requestedRows.isEmpty then (snapshotRepo.listPage(userId, 1).execute, 1)
      else (requestedRows, page)
    SnapshotPage(rows.take(SnapshotPage.pageSize), actualPage, rows.size > SnapshotPage.pageSize)

  def create(userId: Long, data: SnapshotFormData): SnapshotCreationResult =
    snapshotRepo.create(userId, data).execute
