package mocks

import org.mockito.Mockito.*
import org.scalatestplus.mockito.MockitoSugar

import models.{Account, AccountWithInstitution, AccountWithLatestBalance}
import java.time.LocalDate
import services.AccountService

trait MockAccountService extends MockitoSugar:
  val mockAccountService = mock[AccountService]

  def mockListAccounts(userId: Long, accounts: AccountWithInstitution*): Unit =
    when(mockAccountService.listAccounts(userId)).thenReturn(accounts.toList)

  def mockListAccountsWithLatestBalanceBefore(userId: Long, date: LocalDate, accounts: AccountWithLatestBalance*): Unit =
    when(mockAccountService.listAccountsWithLatestBalanceBefore(userId, date)).thenReturn(accounts.toList)

  def mockListArchivedAccounts(userId: Long, accounts: AccountWithInstitution*): Unit =
    when(mockAccountService.listArchivedAccounts(userId)).thenReturn(accounts.toList)

  def mockFindAccount(accountId: Long, userId: Long)(account: Option[Account]): Unit =
    when(mockAccountService.findById(accountId, userId)).thenReturn(account)

  def mockAddAccount(institutionId: Long, userId: Long, name: String)(result: Option[Long]): Unit =
    when(mockAccountService.addAccount(institutionId, userId, name)).thenReturn(result)

  def mockRenameAccount(accountId: Long, userId: Long, name: String)(result: Boolean): Unit =
    when(mockAccountService.renameAccount(accountId, userId, name)).thenReturn(result)

  def mockArchiveAccount(accountId: Long, userId: Long)(result: Option[String]): Unit =
    when(mockAccountService.archiveAccount(accountId, userId)).thenReturn(result)

  def mockUnarchiveAccount(accountId: Long, userId: Long)(result: Option[String]): Unit =
    when(mockAccountService.unarchiveAccount(accountId, userId)).thenReturn(result)
