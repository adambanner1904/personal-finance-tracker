package controllers

import play.api.mvc.{MessagesControllerComponents, MessagesAbstractController}
import javax.inject.{Inject, Singleton}
import action.{UserAction, UserRequest}
import forms.snapshots.AddSnapshotForm.addSnapshotForm

@Singleton
class AddSnapshotController @Inject() (
  authenticatedAction: UserAction,
  val mcc: MessagesControllerComponents
) extends MessagesAbstractController(mcc) {

  def get() = authenticatedAction { implicit request: UserRequest[?] =>
    // val accounts = 
    Ok(views.html.snapshots.create(addSnapshotForm))
  }
}