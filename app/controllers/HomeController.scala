package controllers

import play.api.*
import play.api.mvc.*

import action.UserAction

import javax.inject.*
import action.UserRequest

@Singleton
class HomeController @Inject() (
  val controllerComponents: ControllerComponents,
  val authenticatedAction: UserAction,
) extends BaseController:
  def index() = Action { implicit request: Request[?] =>
    Ok(views.html.index())
  }

  def home() = authenticatedAction { implicit request: UserRequest[?] =>
    Ok(views.html.home())
  }
