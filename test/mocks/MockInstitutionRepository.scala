package mocks

import org.typelevel.doobie.free.connection.pure
import models.Institution
import models.errors.AddInstitutionError
import persistence.InstitutionRepository
import org.mockito.Mockito.when
import org.scalatestplus.mockito.MockitoSugar

trait MockInstitutionRepository extends MockitoSugar:
  
  val mockInstitutionRepo = mock[InstitutionRepository]

  def mockInsert(name: String, userId: Long)(response: Either[AddInstitutionError, Long]): Unit =
    when(mockInstitutionRepo.insert(name, userId)).thenReturn(pure(response))

  def mockList(userId: Long, institutions: Institution*): Unit =
    when(mockInstitutionRepo.list(userId)).thenReturn(pure(institutions.toList))

  def mockRename(institutionId: Long, userId: Long)(newName: String): Unit =
    when(mockInstitutionRepo.rename(institutionId, userId)(newName)).thenReturn(pure(()))