package config

import javax.inject.{Inject, Singleton}
import play.api.Configuration

import scala.concurrent.duration.*

@Singleton
class AppConfig @Inject() (configuration: Configuration):
  lazy val sessionTimeToLive: FiniteDuration = configuration.get[FiniteDuration]("auth.session.timeToLive")
  lazy val authCookieSecure: Boolean = configuration.get[Boolean]("play.http.session.secure")
