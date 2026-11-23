package services

import forms.snapshots.SnapshotFormData
import implicits.Repository.*
import models.{SnapshotCreationResult, SnapshotDetail, SnapshotOverview, SnapshotPage, SnapshotUpdateResult}
import org.postgresql.util.PSQLException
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

  def overview(userId: Long): SnapshotOverview =
    val snapshots = snapshotRepo.latestTwo(userId).execute
    SnapshotOverview(snapshots.headOption, snapshots.drop(1).headOption)

  def findById(snapshotId: Long, userId: Long): Option[SnapshotDetail] =
    snapshotRepo.findById(snapshotId, userId).execute

  def update(snapshotId: Long, userId: Long, data: SnapshotFormData): SnapshotUpdateResult =
    // Catch outside execute: the failed transaction has already rolled back.
    try snapshotRepo.update(snapshotId, userId, data).execute
    catch
      case error: PSQLException
          if error.getSQLState == "23505" &&
            Option(error.getServerErrorMessage).exists(
              _.getConstraint == "snapshots_user_id_snapshot_date_key",
            ) =>
        SnapshotUpdateResult.DuplicateDate

  def delete(snapshotId: Long, userId: Long): Boolean =
    snapshotRepo.delete(snapshotId, userId).execute

  def create(userId: Long, data: SnapshotFormData): SnapshotCreationResult =
    snapshotRepo.create(userId, data).execute
