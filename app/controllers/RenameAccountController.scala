package controllers

import javax.inject.{Inject, Singleton}

import action.*
import forms.accounts.{RenameAccountData, RenameAccountForm}
import play.api.mvc.*
import services.AccountService

@Singleton
class RenameAccountController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def get(accountId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    accountService.findById(accountId, request.userId) match
      case Some(account) =>
        Ok(views.html.accounts.rename(
          account,
          RenameAccountForm.renameAccountForm.fill(RenameAccountData(account.name)),
        ))
      case None =>
        NotFound
  }

  def post(accountId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    accountService.findById(accountId, request.userId) match
      case None =>
        NotFound
      case Some(account) =>
        val boundForm = RenameAccountForm.renameAccountForm.bindFromRequest()
        boundForm.fold(
          formWithErrors =>
            BadRequest(views.html.accounts.rename(account, formWithErrors)),
          accountData =>
            if accountService.renameAccount(accountId, request.userId, accountData.name) then
              Redirect(routes.AccountsController.list())
                .flashing("success" -> s"Account '${account.name}' renamed to '${accountData.name}'.")
            else
              NotFound
        )
  }
