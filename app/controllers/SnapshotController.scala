package controllers

import action.{UserAction, UserRequest}
import javax.inject.{Inject, Singleton}
import play.api.mvc.{MessagesAbstractController, MessagesControllerComponents}
import services.SnapshotService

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
