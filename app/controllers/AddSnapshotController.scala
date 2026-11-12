package controllers

import play.api.mvc.{MessagesControllerComponents, MessagesAbstractController}
import javax.inject.{Inject, Singleton}
import action.{UserAction, UserRequest}
import forms.snapshots.AddSnapshotForm.loadSnapshotForm
import forms.snapshots.{SnapshotLoadData, SnapshotLoadEntryData}
import services.AccountService
import java.time.{LocalDate, ZoneId}

@Singleton
class AddSnapshotController @Inject() (
  authenticatedAction: UserAction,
  accountService: AccountService,
  val mcc: MessagesControllerComponents
) extends MessagesAbstractController(mcc) {

  def get() = authenticatedAction { implicit request: UserRequest[?] =>
    renderDefaults(LocalDate.now(ZoneId.of("Europe/London")), None)
  }

  def load() = authenticatedAction { implicit request: UserRequest[?] =>
    loadSnapshotForm.bindFromRequest().fold(
      formWithErrors =>
        val accounts = accountService.listAccounts(request.userId)
        // Submitted IDs only associate raw inputs; the server list controls eligibility.
        val balancesByAccountId = formWithErrors("entries").indexes.flatMap { index =>
          formWithErrors(s"entries[$index].accountId").value.flatMap(_.toLongOption).map { accountId =>
            accountId -> formWithErrors(s"entries[$index].balance").value.getOrElse("")
          }
        }.toMap
        val entries = accounts.zipWithIndex.flatMap { (row, index) =>
          Seq(
            s"entries[$index].accountId" -> row.account.id.toString,
            s"entries[$index].balance" -> balancesByAccountId.getOrElse(row.account.id, ""),
          )
        }
        val data = formWithErrors.data.filterNot { (key, _) =>
          key == "entries" || key.startsWith("entries[")
        } ++ entries
        BadRequest(views.html.snapshots.create(formWithErrors.copy(data = data), accounts)),
      data => renderDefaults(data.date, data.notes)
    )
  }

  private def renderDefaults(date: LocalDate, notes: Option[String])(implicit request: UserRequest[?]) = {
    val accounts = accountService.listAccountsWithLatestBalanceBefore(request.userId, date)
    val data = SnapshotLoadData(
      date,
      notes,
      accounts.map(row => SnapshotLoadEntryData(row.account.id.toString, row.latestBalance.fold("")(_.toString))),
    )
    Ok(views.html.snapshots.create(
      loadSnapshotForm.fill(data),
      accounts.map(row => models.AccountWithInstitution(row.account, row.institutionName)),
    ))
  }
}
