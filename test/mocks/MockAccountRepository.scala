package mocks

import models.{Account, AccountWithInstitution, AccountWithLatestBalance}
import java.time.LocalDate
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar
import org.typelevel.doobie.free.connection.pure
import persistence.AccountRepository

trait MockAccountRepository extends MockitoSugar:
  val mockAccountRepository = mock[AccountRepository]

  def mockListAccounts(userId: Long, accounts: AccountWithInstitution*): Unit =
    when(mockAccountRepository.list(userId)).thenReturn(pure(accounts.toList))

  def mockListAccountsWithLatestBalanceBefore(userId: Long, date: LocalDate, accounts: AccountWithLatestBalance*): Unit =
    when(mockAccountRepository.listWithLatestBalanceBefore(userId, date)).thenReturn(pure(accounts.toList))

  def mockListArchivedAccounts(userId: Long, accounts: AccountWithInstitution*): Unit =
    when(mockAccountRepository.listArchived(userId)).thenReturn(pure(accounts.toList))

  def mockFindAccount(accountId: Long, userId: Long)(account: Option[Account]): Unit =
    when(mockAccountRepository.findById(accountId, userId)).thenReturn(pure(account))

  def mockInsertAccount(institutionId: Long, userId: Long, name: String, category: models.Category)(id: Option[Long]): Unit =
    when(mockAccountRepository.insert(institutionId, userId, name, category)).thenReturn(pure(id))

  def mockUpdateAccount(accountId: Long, userId: Long, name: String, category: models.Category)(updated: Boolean): Unit =
    when(mockAccountRepository.update(accountId, userId, name, category)).thenReturn(pure(updated))

  def mockArchiveAccount(accountId: Long, userId: Long)(name: Option[String]): Unit =
    when(mockAccountRepository.archive(accountId, userId)).thenReturn(pure(name))

  def mockUnarchiveAccount(accountId: Long, userId: Long)(name: Option[String]): Unit =
    when(mockAccountRepository.unarchive(accountId, userId)).thenReturn(pure(name))
