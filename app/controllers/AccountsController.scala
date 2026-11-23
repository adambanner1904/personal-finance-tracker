package controllers

import javax.inject.{Inject, Singleton}

import action.*
import play.api.mvc.*
import services.{AccountService, InstitutionService}
import forms.ordering.ReorderForm
import models.ReorderResult
import play.api.libs.json.Json

@Singleton
class AccountsController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  institutionService: InstitutionService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def list() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.accounts.list(accountService.listAccounts(request.userId)))
  }

  def detail(accountId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    val detail = for
      account <- accountService.findById(accountId, request.userId)
      institution <- institutionService.findById(account.institutionId, request.userId)
    yield (account, institution)
    detail match
      case Some((account, institution)) => Ok(views.html.accounts.detail(account, institution))
      case None => NotFound
  }

  def reorder(institutionId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    ReorderForm.form
      .bindFromRequest()
      .fold(
        _ => BadRequest(Json.obj("error" -> "Invalid order. Reload the page and try again.")),
        ids =>
          accountService.reorder(institutionId, request.userId, ids) match
            case ReorderResult.Saved(saved) => Ok(Json.obj("ids" -> saved.map(_.toString)))
            case ReorderResult.InvalidOrder =>
              Conflict(
                Json.obj("error" -> "The account list has changed. Reload the page and try again."),
              )
            case ReorderResult.NotFound => NotFound,
      )
  }

  def archived() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.accounts.archivedList(accountService.listArchivedAccounts(request.userId)))
  }

  def archive(accountId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    accountService.archiveAccount(accountId, request.userId) match
      case Some(name) =>
        Redirect(routes.AccountsController.list())
          .flashing("success" -> s"Account '$name' archived.")
      case None =>
        Redirect(routes.AccountsController.list())
          .flashing("error" -> s"Account with ID $accountId not found.")
  }

  def unarchive(accountId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    accountService.unarchiveAccount(accountId, request.userId) match
      case Some(name) =>
        Redirect(routes.AccountsController.archived())
          .flashing("success" -> s"Account '$name' unarchived.")
      case None =>
        Redirect(routes.AccountsController.archived())
          .flashing("error" -> s"Account with ID $accountId not found.")
  }
