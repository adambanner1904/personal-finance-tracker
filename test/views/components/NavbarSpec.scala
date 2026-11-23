package views.components

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class NavbarSpec extends AnyWordSpec with Matchers:
  private def attribute(attributes: String, name: String): String =
    (name + "=\"([^\"]*)\"").r.findFirstMatchIn(attributes).map(_.group(1)).getOrElse("")

  "The authenticated navbar" should {
    for (section, label, url) <- List(
        ("dashboard", "Dashboard", "/home"),
        ("snapshots", "Snapshots", "/snapshots"),
        ("accounts", "Accounts", "/accounts"),
        ("institutions", "Institutions", "/institutions"),
      )
    do
      s"highlight only $label when its section is selected" in {
        val html   = _root_.views.html.components.navbar.render(section).body
        val active = "<a\\b([^>]*)>([^<]+)</a>".r
          .findAllMatchIn(html)
          .filter { link =>
            attribute(link.group(1), "class").split("\\s+").contains("is-active")
          }
          .map(link => (attribute(link.group(1), "href"), link.group(2)))
          .toList
        active shouldBe List(url -> label)
      }

    "link Dashboard to the existing home route and preserve logout" in {
      val html = _root_.views.html.components.navbar.render("snapshots").body
      html should include("href=\"/home\"")
      html should not include "/dashboard"
      html should include("href=\"/auth/log-out\"")
    }
  }
