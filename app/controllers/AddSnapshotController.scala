package controllers

import play.api.mvc.{MessagesAbstractController, MessagesControllerComponents}
import javax.inject.{Inject, Singleton}
import action.{UserAction, UserRequest}
import forms.snapshots.AddSnapshotForm.{addSnapshotForm, loadSnapshotForm}
import forms.snapshots.{SnapshotLoadData, SnapshotLoadEntryData}
import models.{AccountWithInstitution, SnapshotCreationResult}
import play.api.data.Form
import services.{AccountService, SnapshotService}
import java.time.{LocalDate, ZoneId}

@Singleton
class AddSnapshotController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  snapshotService: SnapshotService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):

  def get() = authenticatedAction { implicit request: UserRequest[?] =>
    renderDefaults(LocalDate.now(ZoneId.of("Europe/London")), None)
  }

  def load() = authenticatedAction { implicit request: UserRequest[?] =>
    loadSnapshotForm
      .bindFromRequest()
      .fold(
        formWithErrors => renderErrors(formWithErrors, accountService.listAccounts(request.userId)),
        data => renderDefaults(data.date, data.notes),
      )
  }

  def post() = authenticatedAction { implicit request: UserRequest[?] =>
    val rawForm = loadSnapshotForm.bindFromRequest()
    addSnapshotForm(LocalDate.now(ZoneId.of("Europe/London")))
      .bindFromRequest()
      .fold(
        invalid =>
          val accounts     = accountService.listAccounts(request.userId)
          val submittedIds = rawForm("entries").indexes.map { index =>
            rawForm(s"entries[$index].accountId").value.flatMap(_.toLongOption)
          }
          val invalidForm = rawForm.copy(errors = invalid.errors)
          val reviewed    =
            if accounts.isEmpty then
              invalidForm.withGlobalError("An active account is required to create a snapshot.")
            else if submittedIds
                .exists(_.isEmpty) || submittedIds.flatten.distinct.size != submittedIds.size ||
              submittedIds.flatten.toSet != accounts.map(_.account.id).toSet
            then
              invalidForm.withGlobalError(
                "Active accounts have changed or the submitted accounts are invalid. Review the updated list; newly active accounts are blank and accounts no longer active have been removed.",
              )
            else invalidForm
          renderErrors(reviewed, accounts)
        ,
        data =>
          snapshotService.create(request.userId, data) match
            case SnapshotCreationResult.Saved(_) =>
              Redirect(routes.SnapshotController.list()).flashing("success" -> "Snapshot created.")
            case SnapshotCreationResult.DuplicateDate =>
              renderErrors(
                rawForm.withError("date", "A snapshot already exists for this date."),
                accountService.listAccounts(request.userId),
              )
            case SnapshotCreationResult.AccountsChanged(accounts) =>
              renderErrors(
                rawForm.withGlobalError(
                  "Active accounts have changed or the submitted accounts are invalid. Review the updated list: newly active accounts are blank and accounts no longer active have been removed.",
                ),
                accounts,
              )
            case SnapshotCreationResult.NoActiveAccounts =>
              renderErrors(
                rawForm.withGlobalError("An active account is required to create a snapshot."),
                List.empty,
              ),
      )
  }

  private def renderErrors(form: Form[SnapshotLoadData], accounts: List[AccountWithInstitution])(
    implicit request: UserRequest[?],
  ) =
    // Submitted IDs only associate raw inputs; the server list controls eligibility.
    val indexedIds = form("entries").indexes.flatMap { index =>
      form(s"entries[$index].accountId").value.flatMap(_.toLongOption).map(index -> _)
    }.toMap
    val balancesById = indexedIds.map { (index, id) =>
      id -> form(s"entries[$index].balance").value.getOrElse("")
    }
    val entries = accounts.zipWithIndex.flatMap { (row, index) =>
      Seq(
        s"entries[$index].accountId" -> row.account.id.toString,
        s"entries[$index].balance"   -> balancesById.getOrElse(row.account.id, ""),
      )
    }
    val data = form.data.filterNot { (key, _) =>
      key == "entries" || key.startsWith("entries[")
    } ++ entries
    // Keep field errors attached to the same account if the display order changed.
    val newIndexes = accounts.zipWithIndex.map { (row, index) => row.account.id -> index }.toMap
    val entryKey   = "entries\\[([0-9]+)\\]\\.(.+)".r
    val errors     = form.errors.flatMap { error =>
      error.key match
        case entryKey(index, field) =>
          if field == "accountId" then
            Some(
              error.copy(
                key = "",
                messages = Seq("Submitted accounts are invalid. Review the account list."),
              ),
            )
          else
            indexedIds.get(index.toInt).flatMap(newIndexes.get).map { newIndex =>
              error.copy(key = s"entries[$newIndex].$field")
            }
        case _ => Some(error)
    }
    BadRequest(views.html.snapshots.create(form.copy(data = data, errors = errors), accounts))

  private def renderDefaults(date: LocalDate, notes: Option[String])(implicit
    request: UserRequest[?],
  ) =
    val accounts = accountService.listAccountsWithLatestBalanceBefore(request.userId, date)
    val data     = SnapshotLoadData(
      date,
      notes,
      accounts.map(row =>
        SnapshotLoadEntryData(row.account.id.toString, row.latestBalance.fold("")(_.toString)),
      ),
    )
    Ok(
      views.html.snapshots.create(
        loadSnapshotForm.fill(data),
        accounts.map(row => models.AccountWithInstitution(row.account, row.institutionName)),
      ),
    )
