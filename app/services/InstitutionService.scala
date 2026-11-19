package services

import models.errors.AddInstitutionError

import persistence.InstitutionRepository

import javax.inject.{Inject, Singleton}
import implicits.Repository.*
import models.db.Transactor
import models.{Institution, ReorderResult}

@Singleton
class InstitutionService @Inject (implicit
  val xa: Transactor,
  institutionRepo: InstitutionRepository,
):
  def listInstitutions(userId: Long): List[Institution] =
    institutionRepo.list(userId).execute

  def listArchivedInstitutions(userId: Long): List[Institution] =
    institutionRepo.listArchived(userId).execute

  def reorder(userId: Long, ids: Seq[Long]): ReorderResult =
    institutionRepo.reorder(userId, ids).execute

  def findById(id: Long, userId: Long): Option[Institution] =
    institutionRepo.findById(id, userId).execute

  def addInstitution(name: String, userId: Long): Either[AddInstitutionError, Long] =
    institutionRepo.insert(name, userId).execute

  def renameInstitution(institutionId: Long, userId: Long)(newName: String): Unit =
    institutionRepo.rename(institutionId, userId)(newName).execute

  def archiveInstitution(institutionId: Long, userId: Long): String =
    institutionRepo.archive(institutionId, userId).execute

  def unarchiveInstitution(institutionId: Long, userId: Long): String =
    institutionRepo.unarchive(institutionId, userId).execute
