package controllers

import play.api.mvc.*
import javax.inject.{Inject, Singleton}
import action.*
import forms.institutions.{RenameInstitutionData, RenameInstitutionForm}
import services.InstitutionService

@Singleton
class RenameInstitutionController @Inject() (
  authenticatedAction: UserAction,
  institutionService: InstitutionService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def get(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    institutionService.findById(institutionId, request.userId) match
      case Some(institution) =>
        Ok(views.html.institutions.rename(
          institution,
          RenameInstitutionForm.renameInstitutionForm.fill(RenameInstitutionData(institution.name)),
        ))
      case None => NotFound
  }

  def post(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    institutionService.findById(institutionId, request.userId) match
      case None => NotFound
      case Some(institution) =>
        RenameInstitutionForm.renameInstitutionForm.bindFromRequest().fold(
          errors => BadRequest(views.html.institutions.rename(institution, errors)),
          data =>
            institutionService.renameInstitution(institutionId, request.userId)(data.name)
            Redirect(routes.InstitutionsController.detail(institutionId))
              .flashing("success" -> s"Institution '${data.name}' updated."),
        )
  }
