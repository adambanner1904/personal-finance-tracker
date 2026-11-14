package config

import com.typesafe.config.ConfigFactory
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec
import play.api.Configuration

class ProductionConfigSpec extends AnyWordSpec with Matchers:
  "Production configuration" should:
    "apply DATABASE_USERNAME to the key used by the database provider" in {
      val production = ConfigFactory.parseResources("application-prod.conf")
      val resolved = ConfigFactory.parseString("DATABASE_USERNAME = deployment_user")
        .withFallback(production)
        .resolve()

      resolved.getString("db.default.username") shouldBe "deployment_user"
    }

    "retain the development username when no environment override is supplied" in {
      val production = ConfigFactory.parseResources("application-prod.conf")
      val resolved = production.resolve(com.typesafe.config.ConfigResolveOptions.defaults().setUseSystemEnvironment(false))

      resolved.getString("db.default.username") shouldBe "pft_app"
    }

    "enable Secure authentication cookies in production" in {
      val production = ConfigFactory.parseResources("application-prod.conf").resolve()
      new AppConfig(Configuration(production)).authCookieSecure shouldBe true
    }

    "allow authentication cookies over local development HTTP" in {
      val development = ConfigFactory.parseResources("application.conf").resolve()
      new AppConfig(Configuration(development)).authCookieSecure shouldBe false
    }
