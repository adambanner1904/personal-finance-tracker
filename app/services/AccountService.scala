package services

import javax.inject.{Inject, Singleton}
import java.time.LocalDate

import implicits.Repository.*
import models.*
import models.db.Transactor
import persistence.AccountRepository

@Singleton
class AccountService @Inject() (implicit
  val xa: Transactor,
  accountRepo: AccountRepository,
):
  def listAccounts(userId: Long): List[AccountWithInstitution] =
    accountRepo.list(userId).execute

  def listArchivedAccounts(userId: Long): List[AccountWithInstitution] =
    accountRepo.listArchived(userId).execute

  def listAccountsWithLatestBalance(userId: Long): List[AccountWithLatestBalance] =
    accountRepo.listWithLastestBalance(userId).execute

  def listAccountsWithLatestBalanceBefore(
    userId: Long,
    date: LocalDate,
  ): List[AccountWithLatestBalance] =
    accountRepo.listWithLatestBalanceBefore(userId, date).execute

  def reorder(institutionId: Long, userId: Long, ids: Seq[Long]): ReorderResult =
    accountRepo.reorder(institutionId, userId, ids).execute

  def findById(accountId: Long, userId: Long): Option[Account] =
    accountRepo.findById(accountId, userId).execute

  def addAccount(institutionId: Long, userId: Long, name: String, category: Category): Option[Long] =
    accountRepo.insert(institutionId, userId, name, category).execute

  def updateAccount(accountId: Long, userId: Long, name: String, category: Category): Boolean =
    accountRepo.update(accountId, userId, name, category).execute

  def archiveAccount(accountId: Long, userId: Long): Option[String] =
    accountRepo.archive(accountId, userId).execute

  def unarchiveAccount(accountId: Long, userId: Long): Option[String] =
    accountRepo.unarchive(accountId, userId).execute
