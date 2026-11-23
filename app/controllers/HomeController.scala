package controllers

import play.api.*
import play.api.mvc.*

import action.UserAction
import services.SnapshotService

import javax.inject.*
import action.UserRequest

@Singleton
class HomeController @Inject() (
  val controllerComponents: ControllerComponents,
  val authenticatedAction: UserAction,
  snapshotService: SnapshotService,
) extends BaseController:
  def index() = Action { implicit request: Request[?] =>
    Ok(views.html.index())
  }

  def home() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.home(snapshotService.overview(request.userId)))
  }
