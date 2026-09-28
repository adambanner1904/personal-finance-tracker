package controllers

import play.api.*
import play.api.mvc.*

import javax.inject.{Inject, Singleton}
import action.*
import services.InstitutionService

@Singleton
class ListArchivedInstitutionsController @Inject()(
  authenticatedAction: UserAction,
  institutionService: InstitutionService,
  val mcc: MessagesControllerComponents
) extends MessagesAbstractController(mcc):
  // This controller will handle listing archived institutions for a user.
  // It will use the InstitutionService to fetch archived institutions and render them in a view.

  def get() = authenticatedAction { implicit request: UserRequest[?] =>
    val archivedInstitutions = institutionService.listArchivedInstitutions(request.userId)
    Ok(views.html.institutions.archivedList(archivedInstitutions))
  }