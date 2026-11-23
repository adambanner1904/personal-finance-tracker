package controllers

import basespecs.ControllerSpec
import mocks.{MockAccountService, MockInstitutionService}
import play.api.test.Helpers.*
import testdata.{FakeAccounts, FakeRequests}

class AccountsControllerSpec
    extends ControllerSpec
    with MockAccountService
    with MockInstitutionService
    with FakeAccounts
    with FakeRequests:

  val controller = new AccountsController(fakeUserAction, mockAccountService, mockInstitutionService, mcc)

  "AccountsController" should {
    "render active accounts with their institution" in {
      mockListAccounts(validUserId, currentAccountWithInstitution)

      val result = controller.list().apply(userRequest)

      status(result) shouldBe OK
      contentAsString(result) should include(currentAccount.name)
      contentAsString(result) should include("Halifax")
      contentAsString(result) should include("Archived accounts")
    }

    "render archived accounts" in {
      mockListArchivedAccounts(validUserId, archivedAccountWithInstitution)

      val result = controller.archived().apply(userRequest)

      status(result) shouldBe OK
      contentAsString(result) should include(archivedAccount.name)
      contentAsString(result) should include("Halifax")
      contentAsString(result) should include(routes.AccountsController.detail(archivedAccount.id).url)
      contentAsString(result) should not include ">Unarchive</a>"
    }

    "archive and unarchive accounts with feedback" in {
      mockArchiveAccount(currentAccount.id, validUserId)(Some(currentAccount.name))
      mockUnarchiveAccount(archivedAccount.id, validUserId)(Some(archivedAccount.name))

      val archivedResult = controller.archive(currentAccount.id).apply(userRequest)
      val unarchivedResult = controller.unarchive(archivedAccount.id).apply(userRequest)

      status(archivedResult) shouldBe SEE_OTHER
      redirectLocation(archivedResult) shouldBe Some(routes.AccountsController.list().url)
      flash(archivedResult).get("success") shouldBe Some(s"Account '${currentAccount.name}' archived.")
      status(unarchivedResult) shouldBe SEE_OTHER
      redirectLocation(unarchivedResult) shouldBe Some(routes.AccountsController.archived().url)
      flash(unarchivedResult).get("success") shouldBe Some(s"Account '${archivedAccount.name}' unarchived.")
    }
  }
