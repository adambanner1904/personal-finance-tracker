package controllers

import play.api.*

import play.api.test.Helpers.*

import basespecs.ControllerSpec
import mocks.MockInstitutionService
import testdata.FakeInstitutions

class ListInstitutionsControllerSpec 
  extends ControllerSpec 
  with MockInstitutionService
  with FakeInstitutions:

  val controller = new InstitutionsController(
    fakeUserAction,
    mockInstitutionService,
    mcc
  )
  
  "InstitutionsController" should {
    "return a list of institutions" in {
      mockListInstitutions(validUserId, halifax, starling)

      // Call the controller action
      val result = controller.list().apply(userRequest)

      // Verify the result
      status(result) shouldBe OK
      contentAsString(result) should include(halifax.name)
      contentAsString(result) should include(starling.name)
    }

    "return a list of archived accounts in the institutions list" in {
      mockListArchivedInstitutions(validUserId, halifax, starling)
      // Call the controller action
      val result = controller.archived().apply(userRequest)

      // Verify the result
      status(result) shouldBe OK
      contentAsString(result) should include(halifax.name)
      contentAsString(result) should include(starling.name)
    }

    "archive an institution and redirect to the list" in {
      mockArchiveInstitution(halifax.id, validUserId)(halifax.name)

      val result = controller.archive(halifax.id).apply(userRequest)

      // Verify the result
      status(result) shouldBe SEE_OTHER
      redirectLocation(result).value shouldBe routes.InstitutionsController.list().url
      flash(result).get("success").value shouldBe s"Institution '${halifax.name}' archived."
    }

    "unarchive an institution and redirect to the list" in {
      mockUnarchiveInstitution(halifax.id, validUserId)(halifax.name)

      val result = controller.unarchive(halifax.id).apply(userRequest)

      // Verify the result
      status(result) shouldBe SEE_OTHER
      redirectLocation(result).value shouldBe routes.InstitutionsController.archived().url
      flash(result).get("success").value shouldBe s"Institution '${halifax.name}' unarchived."
    }
  }