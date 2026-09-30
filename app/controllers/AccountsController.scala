package controllers

import javax.inject.{Inject, Singleton}

import action.*
import play.api.mvc.*
import services.AccountService

@Singleton
class AccountsController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def list() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.accounts.list(accountService.listAccounts(request.userId)))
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
