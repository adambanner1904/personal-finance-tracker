package controllers

import javax.inject.{Inject, Singleton}

import action.*
import forms.accounts.AddAccountForm.addAccountForm
import play.api.mvc.*
import services.{AccountService, InstitutionService}

@Singleton
class AddAccountController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  institutionService: InstitutionService,
  mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def get() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.accounts.create(addAccountForm, institutionService.listInstitutions(request.userId)))
  }

  def post() = authenticatedAction { implicit request: UserRequest[?] =>
    val institutions = institutionService.listInstitutions(request.userId)
    val boundForm = addAccountForm.bindFromRequest()
    boundForm.fold(
      formWithErrors =>
        BadRequest(views.html.accounts.create(formWithErrors, institutions)),
      accountData =>
        accountService.addAccount(accountData.institutionId, request.userId, accountData.name, accountData.category) match
          case Some(_) =>
            Redirect(routes.AccountsController.list())
              .flashing("success" -> s"Account '${accountData.name}' created.")
          case None =>
            BadRequest(
              views.html.accounts.create(
                boundForm.withError("institutionId", "Choose an active institution."),
                institutions,
              )
            )
    )
  }
