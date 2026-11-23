package controllers

import basespecs.ControllerSpec
import mocks.MockAccountService
import play.api.test.Helpers.*
import testdata.{FakeAccounts, FakeRequests}

class RenameAccountControllerSpec
    extends ControllerSpec
    with MockAccountService
    with FakeAccounts
    with FakeRequests:

  val controller = new RenameAccountController(fakeUserAction, mockAccountService, mcc)

  "RenameAccountController" should {
    "render the combined edit form for an account owned by the user" in {
      mockFindAccount(currentAccount.id, validUserId)(Some(currentAccount))

      val result = controller.get(currentAccount.id).apply(userRequest)

      status(result) shouldBe OK
      contentAsString(result) should include("Edit Account")
      contentAsString(result) should include(currentAccount.name)
      contentAsString(result) should include("<label for=\"name\">Name</label>")
    }

    "return not found for an account not owned by the user" in {
      mockFindAccount(currentAccount.id, validUserId)(None)

      val result = controller.get(currentAccount.id).apply(userRequest)

      status(result) shouldBe NOT_FOUND
    }

    "rename a valid account and reject an empty name" in {
      mockFindAccount(currentAccount.id, validUserId)(Some(currentAccount))
      mockUpdateAccount(currentAccount.id, validUserId, "Renamed Account", models.Category.Pension)(true)
      val validRequest = fakeUserRequest(
        validSession,
        routes.RenameAccountController.post(currentAccount.id).url,
        Some(Map("name" -> "Renamed Account", "category" -> "Pension")),
      )

      val validResult = controller.post(currentAccount.id).apply(validRequest)

      status(validResult) shouldBe SEE_OTHER
      redirectLocation(validResult) shouldBe Some(routes.AccountsController.detail(currentAccount.id).url)
      flash(validResult).get("success") shouldBe Some(
        "Account 'Renamed Account' updated."
      )

      mockFindAccount(currentAccount.id, validUserId)(Some(currentAccount))
      val invalidRequest = fakeUserRequest(
        validSession,
        routes.RenameAccountController.post(currentAccount.id).url,
        Some(Map("name" -> "")),
      )
      val invalidResult = controller.post(currentAccount.id).apply(invalidRequest)

      status(invalidResult) shouldBe BAD_REQUEST
      contentAsString(invalidResult) should include("This field is required")
    }
  }
