package controllers

import play.api.*
import play.api.mvc.*

import action.*

import javax.inject.{Inject, Singleton}
import services.InstitutionService


@Singleton
class InstitutionsController @Inject() (
  authenticatedAction: UserAction, 
  institutionService: InstitutionService,
  val mcc: MessagesControllerComponents
) extends MessagesAbstractController(mcc):
    
  def list() = authenticatedAction { implicit request: UserRequest[?] =>
    val institutions = institutionService.listInstitutions(request.userId)
    Ok(views.html.institutions.list(institutions))
  }

  def archived() = authenticatedAction { implicit request: UserRequest[?] =>
    val archivedInstitutions = institutionService.listArchivedInstitutions(request.userId)
    Ok(views.html.institutions.archivedList(archivedInstitutions))
  }
  
  def archive(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    val archivedInstitution = institutionService.archiveInstitution(institutionId, request.userId)
    Redirect(routes.InstitutionsController.list())
      .flashing("success" -> s"Institution '$archivedInstitution' archived.")
  }

  def unarchive(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    val unarchivedInstitution = institutionService.unarchiveInstitution(institutionId, request.userId)
    Redirect(routes.InstitutionsController.archived())
      .flashing("success" -> s"Institution '$unarchivedInstitution' unarchived.")
  }