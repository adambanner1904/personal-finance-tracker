package services

import basespecs.ServiceSpec
import models.errors.AddInstitutionError

import mocks.MockInstitutionRepository
import testdata.FakeInstitutions

class InstitutionServiceSpec 
  extends ServiceSpec 
  with MockInstitutionRepository
  with FakeInstitutions:
  
  lazy val institutionService = new InstitutionService(using xa, mockInstitutionRepo)

  val userId = 1L

  "InstitutionService" should:
    "return an error if the institution already exists" in {
      val name = "Existing Institution"
      mockInsert(name, validUserId)(Left(AddInstitutionError.InstitutionAlreadyExists(name)))

      val result = institutionService.addInstitution(name, userId)
      result shouldBe Left(AddInstitutionError.InstitutionAlreadyExists(name))
    }

    "successfully add a new institution if it does not exist" in {
      val name = "New Institution"
      mockInsert(name, userId)(Right(1))
      
      val result = institutionService.addInstitution(name, userId)
      result shouldBe Right(1)
    }

    "return a list of names of all institutions" in {
      mockList(userId, halifax, starling)

      val result = institutionService.listInstitutions(userId)
      result shouldBe List(halifax, starling)
    }

    "rename an existing institution" in {
      val newName = "Renamed Institution"
      mockRename(halifax.id, userId)(newName)

      val result = institutionService.renameInstitution(halifax.id, userId)(newName)
      result shouldBe ()
    }