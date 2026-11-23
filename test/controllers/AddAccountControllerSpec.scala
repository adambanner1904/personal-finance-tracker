package controllers

import basespecs.ControllerSpec
import mocks.{MockAccountService, MockInstitutionService}
import play.api.test.Helpers.*
import testdata.{FakeAccounts, FakeInstitutions, FakeRequests}

class AddAccountControllerSpec
    extends ControllerSpec
    with MockAccountService
    with MockInstitutionService
    with FakeAccounts
    with FakeInstitutions
    with FakeRequests:

  val controller = new AddAccountController(
    fakeUserAction,
    mockAccountService,
    mockInstitutionService,
    mcc,
  )

  "AddAccountController" should {
    "render the form with the user's institutions" in {
      mockListInstitutions(validUserId, halifax)

      val result = controller.get().apply(userRequest)

      status(result) shouldBe OK
      contentAsString(result) should include("Add Account")
      contentAsString(result) should include(halifax.name)
      contentAsString(result) should include("<label for=\"institutionId\">Institution</label>")
      contentAsString(result) should include("<label for=\"name\">Name</label>")
      contentAsString(result) should not include "numeric"
    }

    "prompt the user to create an institution when none exist" in {
      mockListInstitutions(validUserId)

      val result = controller.get().apply(userRequest)

      status(result) shouldBe OK
      contentAsString(result) should include("Create an active institution")
      contentAsString(result) should include("Add institution")
    }

    "create an account for a valid institution" in {
      mockListInstitutions(validUserId, halifax)
      mockAddAccount(halifax.id, validUserId, currentAccount.name, models.Category.LiquidCapital)(Some(currentAccount.id))
      val request = fakeUserRequest(
        validSession,
        routes.AddAccountController.post().url,
        Some(Map("institutionId" -> halifax.id.toString, "name" -> currentAccount.name, "category" -> "LiquidCapital")),
      )

      val result = controller.post().apply(request)

      status(result) shouldBe SEE_OTHER
      redirectLocation(result) shouldBe Some(routes.AccountsController.list().url)
      flash(result).get("success") shouldBe Some(s"Account '${currentAccount.name}' created.")
    }

    "reject a missing account name and a forged institution id" in {
      mockListInstitutions(validUserId, halifax)
      val blankNameRequest = fakeUserRequest(
        validSession,
        routes.AddAccountController.post().url,
        Some(Map("institutionId" -> halifax.id.toString, "name" -> "")),
      )
      val blankNameResult = controller.post().apply(blankNameRequest)
      status(blankNameResult) shouldBe BAD_REQUEST
      contentAsString(blankNameResult) should include("This field is required")

      mockAddAccount(999L, validUserId, currentAccount.name, models.Category.LiquidCapital)(None)
      val forgedInstitutionRequest = fakeUserRequest(
        validSession,
        routes.AddAccountController.post().url,
        Some(Map("institutionId" -> "999", "name" -> currentAccount.name, "category" -> "LiquidCapital")),
      )
      val forgedInstitutionResult = controller.post().apply(forgedInstitutionRequest)

      status(forgedInstitutionResult) shouldBe BAD_REQUEST
      contentAsString(forgedInstitutionResult) should include("Choose an active institution")
    }
  }
