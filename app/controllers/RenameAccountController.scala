package controllers

import javax.inject.{Inject, Singleton}

import action.*
import forms.accounts.RenameAccountForm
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
          RenameAccountForm.renameAccountForm.bind(Map(
            "name" -> account.name,
            "category" -> account.category.map(_.key).getOrElse(""),
          )).discardingErrors,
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
            if accountService.updateAccount(accountId, request.userId, accountData.name, accountData.category) then
              Redirect(routes.AccountsController.detail(accountId))
                .flashing("success" -> s"Account '${accountData.name}' updated.")
            else
              NotFound
        )
  }
