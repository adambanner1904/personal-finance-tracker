package controllers

import action.{UserAction, UserRequest}
import javax.inject.{Inject, Singleton}
import play.api.mvc.{MessagesAbstractController, MessagesControllerComponents}
import services.SnapshotService
import forms.snapshots.{AddSnapshotForm, SnapshotEntryData, SnapshotFormData}
import models.{SnapshotDetail, SnapshotUpdateResult}
import play.api.data.Form

import java.time.{LocalDate, ZoneId}

@Singleton
class SnapshotController @Inject() (
  authenticatedAction: UserAction,
  snapshotService: SnapshotService,
  val mcc: MessagesControllerComponents,
) extends MessagesAbstractController(mcc):
  def list(page: Option[String] = None) = authenticatedAction { implicit request: UserRequest[?] =>
    val pageNumber = page.flatMap(_.toIntOption).filter(_ > 0).getOrElse(1)
    Ok(views.html.snapshots.list(snapshotService.list(request.userId, pageNumber)))
  }

  def detail(snapshotId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    snapshotService.findById(snapshotId, request.userId) match
      case None           => NotFound
      case Some(snapshot) => Ok(views.html.snapshots.detail(snapshot))
  }

  def edit(snapshotId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    snapshotService.findById(snapshotId, request.userId) match
      case None         => NotFound
      case Some(detail) =>
        val data = SnapshotFormData(
          detail.snapshot.date,
          detail.snapshot.notes,
          detail.entries.map(entry => SnapshotEntryData(entry.accountId, entry.balance)),
        )
        Ok(views.html.snapshots.edit(detail, AddSnapshotForm.addSnapshotForm(today).fill(data)))
  }

  def save(snapshotId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    snapshotService.findById(snapshotId, request.userId) match
      case None         => NotFound
      case Some(detail) =>
        val form = AddSnapshotForm.addSnapshotForm(today).bindFromRequest()
        form.fold(
          errors => renderEditErrors(detail, errors),
          data =>
            snapshotService.update(snapshotId, request.userId, data) match
              case SnapshotUpdateResult.Saved =>
                Redirect(routes.SnapshotController.detail(snapshotId))
                  .flashing("success" -> "Snapshot updated.")
              case SnapshotUpdateResult.NotFound      => NotFound
              case SnapshotUpdateResult.DuplicateDate =>
                renderEditErrors(
                  detail,
                  form.withError("date", "A snapshot already exists for this date."),
                )
              case SnapshotUpdateResult.InvalidEntries =>
                renderEditErrors(
                  detail,
                  form.withGlobalError(
                    "The recorded accounts cannot be changed. Reload the snapshot and try again.",
                  ),
                ),
        )
  }

  def confirmDelete(snapshotId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    snapshotService.findById(snapshotId, request.userId) match
      case None           => NotFound
      case Some(snapshot) => Ok(views.html.snapshots.delete(snapshot))
  }

  def delete(snapshotId: Long) = authenticatedAction { implicit request: UserRequest[?] =>
    if snapshotService.delete(snapshotId, request.userId) then
      Redirect(routes.SnapshotController.list()).flashing("success" -> "Snapshot deleted.")
    else NotFound
  }

  private def renderEditErrors(detail: SnapshotDetail, form: Form[SnapshotFormData])(using
    request: UserRequest[?],
  ) =
    // Names (and therefore display order) can change while the edit form is open.
    val submittedIds = form("entries").indexes.flatMap { index =>
      form(s"entries[$index].accountId").value.flatMap(_.toLongOption).map(index -> _)
    }.toMap
    val balances = submittedIds.map { (index, id) =>
      id -> form(s"entries[$index].balance").value.getOrElse("")
    }
    val indexes = detail.entries.zipWithIndex.map((entry, index) => entry.accountId -> index).toMap
    val entries = detail.entries.zipWithIndex.flatMap { (entry, index) =>
      Seq(
        s"entries[$index].accountId" -> entry.accountId.toString,
        s"entries[$index].balance"   -> balances.getOrElse(entry.accountId, ""),
      )
    }
    val entryKey = "entries\\[([0-9]+)\\]\\.(.+)".r
    val errors   = form.errors.flatMap { error =>
      error.key match
        case entryKey(index, field) =>
          submittedIds.get(index.toInt).flatMap(indexes.get).map { newIndex =>
            error.copy(key = s"entries[$newIndex].$field")
          }
        case _ => Some(error)
    }
    val data =
      form.data.filterNot((key, _) => key == "entries" || key.startsWith("entries[")) ++ entries
    BadRequest(views.html.snapshots.edit(detail, form.copy(data = data, errors = errors)))

  private def today: LocalDate = LocalDate.now(ZoneId.of("Europe/London"))
