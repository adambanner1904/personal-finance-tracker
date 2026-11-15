package services

import forms.snapshots.SnapshotFormData
import implicits.Repository.*
import models.SnapshotCreationResult
import models.db.Transactor
import persistence.SnapshotRepository

import javax.inject.{Inject, Singleton}

@Singleton
class SnapshotService @Inject() (implicit
  val xa: Transactor,
  snapshotRepo: SnapshotRepository,
):
  def create(userId: Long, data: SnapshotFormData): SnapshotCreationResult =
    snapshotRepo.create(userId, data).execute
