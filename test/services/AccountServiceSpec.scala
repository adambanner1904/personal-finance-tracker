package services

import basespecs.ServiceSpec
import mocks.MockAccountRepository
import testdata.FakeAccounts
import models.AccountWithLatestBalance
import java.time.LocalDate
import org.mockito.Mockito.verify

class AccountServiceSpec extends ServiceSpec with MockAccountRepository with FakeAccounts:
  lazy val accountService = new AccountService(using xa, mockAccountRepository)

  "AccountService" should {
    "delegate date-scoped balance reads without losing missing history" in {
      val date = LocalDate.of(2026, 5, 10)
      val withBalance = AccountWithLatestBalance(currentAccount, "Halifax", Some(BigDecimal("12.34")))
      val withoutBalance = AccountWithLatestBalance(currentAccount.copy(id = 3L), "Halifax", None)
      mockListAccountsWithLatestBalanceBefore(validUserId, date, withBalance, withoutBalance)

      accountService.listAccountsWithLatestBalanceBefore(validUserId, date) shouldBe List(withBalance, withoutBalance)
      verify(mockAccountRepository).listWithLatestBalanceBefore(validUserId, date)
    }

    "delegate account reads and lifecycle operations to the repository" in {
      mockListAccounts(validUserId, currentAccountWithInstitution)
      mockListArchivedAccounts(validUserId, archivedAccountWithInstitution)
      mockFindAccount(currentAccount.id, validUserId)(Some(currentAccount))
      mockInsertAccount(currentAccount.institutionId, validUserId, currentAccount.name, models.Category.LiquidCapital)(Some(currentAccount.id))
      mockUpdateAccount(currentAccount.id, validUserId, "Renamed", models.Category.HouseDeposit)(true)
      mockArchiveAccount(currentAccount.id, validUserId)(Some(currentAccount.name))
      mockUnarchiveAccount(archivedAccount.id, validUserId)(Some(archivedAccount.name))

      accountService.listAccounts(validUserId) shouldBe List(currentAccountWithInstitution)
      accountService.listArchivedAccounts(validUserId) shouldBe List(archivedAccountWithInstitution)
      accountService.findById(currentAccount.id, validUserId) shouldBe Some(currentAccount)
      accountService.addAccount(currentAccount.institutionId, validUserId, currentAccount.name, models.Category.LiquidCapital) shouldBe
        Some(currentAccount.id)
      accountService.updateAccount(currentAccount.id, validUserId, "Renamed", models.Category.HouseDeposit) shouldBe true
      accountService.archiveAccount(currentAccount.id, validUserId) shouldBe Some(currentAccount.name)
      accountService.unarchiveAccount(archivedAccount.id, validUserId) shouldBe Some(archivedAccount.name)
    }
  }
