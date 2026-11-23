package controllers

import play.api.*
import play.api.mvc.*

import action.*

import javax.inject.{Inject, Singleton}
import services.InstitutionService
import forms.ordering.ReorderForm
import models.ReorderResult
import play.api.libs.json.Json

@Singleton
class InstitutionsController @Inject() (
  authenticatedAction: UserAction,
  institutionService: InstitutionService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def list() = authenticatedAction { implicit request: UserRequest[?] =>
    val institutions = institutionService.listInstitutions(request.userId)
    Ok(views.html.institutions.list(institutions))
  }

  def detail(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    institutionService.findById(institutionId, request.userId) match
      case Some(institution) => Ok(views.html.institutions.detail(institution))
      case None => NotFound
  }

  def reorder() = authenticatedAction { implicit request: UserRequest[?] =>
    ReorderForm.form
      .bindFromRequest()
      .fold(
        _ => BadRequest(Json.obj("error" -> "Invalid order. Reload the page and try again.")),
        ids =>
          institutionService.reorder(request.userId, ids) match
            case ReorderResult.Saved(saved) => Ok(Json.obj("ids" -> saved.map(_.toString)))
            case ReorderResult.InvalidOrder =>
              Conflict(
                Json.obj(
                  "error" -> "The institution list has changed. Reload the page and try again.",
                ),
              )
            case ReorderResult.NotFound => NotFound,
      )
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
    val unarchivedInstitution =
      institutionService.unarchiveInstitution(institutionId, request.userId)
    Redirect(routes.InstitutionsController.archived())
      .flashing("success" -> s"Institution '$unarchivedInstitution' unarchived.")
  }
